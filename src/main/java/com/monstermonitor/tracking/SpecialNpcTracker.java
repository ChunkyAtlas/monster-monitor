package com.monstermonitor.tracking;

import net.runelite.api.NPC;
import net.runelite.api.gameval.NpcID;

import javax.inject.Singleton;
import java.util.Set;

/**
 * Identifies special NPCs and their death conditions.
 * Personal damage and duplicate prevention are handled by DeathTracker for all NPCs.
 */
@Singleton
public class SpecialNpcTracker {
    private static final Set<Integer> SPECIAL_NPC_IDS = Set.of(
            NpcID.HUEY_HEAD, NpcID.HUEY_HEAD_RESPAWN_PLACEHOLDER,
            NpcID.HUEY_HEAD_INVULNERABLE, NpcID.HUEY_HEAD_DEFEATED, NpcID.HUEY_HEAD_ENRAGED,
            NpcID.AMOXLIATL, NpcID.AMOXLIATL_QUEST,
            NpcID.DUKE_SUCELLUS_INACTIVE, NpcID.DUKE_SUCELLUS_ASLEEP,
            NpcID.DUKE_SUCELLUS_AWAKE, NpcID.DUKE_SUCELLUS_DEAD,
            NpcID.DUKE_SUCELLUS_INACTIVE_QUEST, NpcID.DUKE_SUCELLUS_ASLEEP_QUEST,
            NpcID.DUKE_SUCELLUS_AWAKE_QUEST, NpcID.DUKE_SUCELLUS_DEAD_QUEST,
            NpcID.PMOON_BOSS_BLOOD_MOON_VIS, NpcID.PMOON_BOSS_ECLIPSE_MOON_VIS,
            NpcID.PMOON_BOSS_BLUE_MOON_VIS, NpcID.PMOON_BOSS_BLOOD_MOON,
            NpcID.PMOON_BOSS_BLUE_MOON, NpcID.PMOON_BOSS_ECLIPSE_MOON
    );

    public boolean isSpecialNpc(NPC npc) {
        return SPECIAL_NPC_IDS.contains(npc.getId());
    }

    public boolean shouldLogNpc(NPC npc, boolean actorDeath) {
        switch (npc.getId()) {
            case NpcID.HUEY_HEAD_DEFEATED:
            case NpcID.DUKE_SUCELLUS_DEAD:
            case NpcID.DUKE_SUCELLUS_DEAD_QUEST:
                return true;
            case NpcID.HUEY_HEAD:
            case NpcID.HUEY_HEAD_RESPAWN_PLACEHOLDER:
            case NpcID.HUEY_HEAD_INVULNERABLE:
            case NpcID.HUEY_HEAD_ENRAGED:
            case NpcID.DUKE_SUCELLUS_INACTIVE:
            case NpcID.DUKE_SUCELLUS_ASLEEP:
            case NpcID.DUKE_SUCELLUS_INACTIVE_QUEST:
            case NpcID.DUKE_SUCELLUS_ASLEEP_QUEST:
                return false;
            default:
                return actorDeath || npc.getHealthRatio() == 0;
        }
    }
}
