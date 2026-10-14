package com.monstermonitor.tracking;

import com.monstermonitor.MonsterMonitorPlugin;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Actor;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.WorldView;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.InteractingChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.util.Text;

/**
 * Tracks and manages NPC deaths and interactions for Monster Monitor.
 * This class handles tracking of kills, including special NPCs that do not fire the ActorDeath event.
 */
@Singleton
public class DeathTracker {
    @Inject
    private Client client;
    @Inject
    private MonsterMonitorPlugin plugin;
    @Inject
    private SpecialNpcTracker specialNpcTracker;

    private final Map<NPC, Interaction> interactions = new IdentityHashMap<>();
    private boolean temporossLogged;
    private static final int INTERACTION_TIMEOUT_TICKS = 7;

    private static final Map<String, Set<Integer>> FINAL_PHASE_IDS = Map.ofEntries(
            Map.entry("Kalphite Queen", Set.of(NpcID.KALPHITE_FLYINGQUEEN)),
            Map.entry("The Nightmare", Set.of(NpcID.NIGHTMARE_DEAD, NpcID.NIGHTMARE_DYING)),
            Map.entry("Phosani's Nightmare", Set.of(NpcID.NIGHTMARE_CHALLENGE_DEAD, NpcID.NIGHTMARE_CHALLENGE_DYING)),
            Map.entry("Alchemical Hydra", Set.of(NpcID.HYDRABOSS_FINALDEATH)),
            Map.entry("Hydra", Set.of(NpcID.HYDRA)),
            Map.entry("Phantom Muspah", Set.of(NpcID.MUSPAH_FINAL, NpcID.MUSPAH_FINAL_QUEST)),
            Map.entry("Dusk", Set.of(NpcID.GARGBOSS_DUSK_DEATH)),
            Map.entry("Abyssal Sire", Set.of(NpcID.ABYSSALSIRE_SIRE_PANICKING)),
            Map.entry("Kephri", Set.of(NpcID.TOA_KEPHRI_BOSS_DEAD)),
            Map.entry("Verzik Vitur", Set.of(NpcID.VERZIK_PHASE3, NpcID.VERZIK_PHASE3_STORY, NpcID.VERZIK_PHASE3_HARD)),
            Map.entry("Great Olm", Set.of(NpcID.OLM_HEAD))
    );

    private static final Set<Integer> EXCLUDED_NPC_IDS = Set.of(
            NpcID.HUEY_TAIL, NpcID.HUEY_TAIL_BROKEN, NpcID.HUEY_TAIL_PROJECTILE,
            NpcID.HUEY_BODY_PART, NpcID.HUEY_BODY_PART_BROKEN,
            NpcID.AMOXLIATL_ICE_BLOCK, NpcID.PMOON_BOSS_ICICLE_CRACKED,
            NpcID.OLM_HAND_RIGHT_SPAWNING, NpcID.OLM_HAND_LEFT_SPAWNING,
            NpcID.OLM_HAND_RIGHT, NpcID.OLM_HAND_LEFT,
            NpcID.OLM_HAND_RIGHT_DYING, NpcID.OLM_HAND_LEFT_DYING,
            NpcID.GARGBOSS_DAWN_DEATH
    );

    private static final Set<Integer> DEFEATED_NPC_IDS = Set.of(
            NpcID.NIGHTMARE_DEAD, NpcID.NIGHTMARE_CHALLENGE_DEAD,
            NpcID.HYDRABOSS_FINALDEATH, NpcID.GARGBOSS_DUSK_DEATH, NpcID.TOA_KEPHRI_BOSS_DEAD
    );

    @Subscribe
    public void onInteractingChanged(InteractingChanged event) {
        if (event.getSource() == client.getLocalPlayer() && event.getTarget() instanceof NPC) {
            trackNpc((NPC) event.getTarget(), false);
        }
    }

    @Subscribe
    public void onHitsplatApplied(HitsplatApplied event) {
        if (event.getActor() instanceof NPC && event.getHitsplat().isMine()) {
            trackNpc((NPC) event.getActor(), true);
        }
    }

    private void trackNpc(NPC npc, boolean engaged) {
        Interaction interaction = interactions.computeIfAbsent(npc, ignored -> new Interaction());
        String name = npc.getName();
        if (name != null) {
            interaction.name = Text.removeTags(name).trim();
        }
        interaction.lastTick = client.getTickCount();
        interaction.engaged |= engaged;
    }

    @Subscribe
    public void onActorDeath(ActorDeath event) {
        Actor actor = event.getActor();
        if (actor instanceof NPC) {
            interactions.computeIfAbsent((NPC) actor, ignored -> new Interaction()).dead = true;
        }
    }

    @Subscribe
    public void onChatMessage(ChatMessage event) {
        if ((event.getType() == ChatMessageType.GAMEMESSAGE || event.getType() == ChatMessageType.SPAM)
                && "The skies clear as Tempoross retreats to the depths.".equalsIgnoreCase(Text.removeTags(event.getMessage()).trim())) {
            logTempoross();
        }
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event) {
        if (event.getGameState() == GameState.LOADING) {
            temporossLogged = false;
        }
    }

    private void logTempoross() {
        if (!temporossLogged) {
            // Keep this guard after the NPC despawns so the completion message cannot count it twice.
            temporossLogged = true;
            plugin.logDeath("Tempoross");
        }
    }

    @Subscribe
    public void onNpcDespawned(NpcDespawned event) {
        Interaction interaction = interactions.get(event.getNpc());
        if (interaction != null) {
            interaction.despawned = true;
        }
    }

    @Subscribe
    public void onGameTick(GameTick event) {
        int currentTick = client.getTickCount();
        Iterator<Map.Entry<NPC, Interaction>> iterator = interactions.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<NPC, Interaction> entry = iterator.next();
            NPC npc = entry.getKey();
            Interaction interaction = entry.getValue();
            boolean special = specialNpcTracker.isSpecialNpc(npc);
            boolean recent = currentTick - interaction.lastTick <= INTERACTION_TIMEOUT_TICKS;

            // Defer deaths until the packet's hitsplats and NPC transformations have arrived.
            boolean dead = interaction.dead || npc.getHealthRatio() == 0 || DEFEATED_NPC_IDS.contains(npc.getId());
            if (special) {
                dead = specialNpcTracker.shouldLogNpc(npc, interaction.dead);
            }
            Set<Integer> finalIds = interaction.name == null ? null : FINAL_PHASE_IDS.get(interaction.name);
            if (!interaction.logged && interaction.engaged && (recent || special)
                    && dead && !EXCLUDED_NPC_IDS.contains(npc.getId())
                    && (finalIds == null || finalIds.contains(npc.getId()))) {
                interaction.logged = true;
                if ("Tempoross".equalsIgnoreCase(interaction.name)) {
                    logTempoross();
                } else {
                    plugin.logDeath(interaction.name == null ? "Unnamed NPC" : interaction.name);
                }
            }

            if (special && interaction.logged && !dead && !npc.isDead() && npc.getHealthRatio() > 0) {
                interaction.logged = false;
                interaction.engaged = false;
            }
            interaction.dead = false;

            WorldView worldView = npc.getWorldView();
            boolean active = worldView != null && worldView.npcs().byIndex(npc.getIndex()) == npc;
            if (interaction.despawned || !active || (!special && !recent)) {
                iterator.remove();
            }
        }
    }

    public void reset() {
        interactions.clear();
        temporossLogged = false;
    }

    private static class Interaction {
        private String name;
        private int lastTick;
        private boolean engaged;
        private boolean dead;
        private boolean logged;
        private boolean despawned;
    }
}
