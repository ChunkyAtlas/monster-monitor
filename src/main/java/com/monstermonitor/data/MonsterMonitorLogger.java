package com.monstermonitor.data;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.Filepath;

import javax.inject.Inject;
import javax.inject.Singleton;
import java.io.BufferedReader;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The MonsterMonitorLogger class is responsible for logging and managing data related to NPC kills.
 * It handles reading from and writing to log files specific to each player,
 * maintains the current state of the tracked NPCs, and handles NPC ignore/monitor states.
 */
@Singleton
@Slf4j
public class MonsterMonitorLogger {
	private static final TypeToken<Map<String, NpcData>> LOG_TYPE = new TypeToken<Map<String, NpcData>>() {};
	@Inject
	private Gson gson;
	@Inject
	private ScheduledExecutorService executor;
	private CompletableFuture<Void> pendingWork = CompletableFuture.completedFuture(null);
	private Session session;
	private ScheduledFuture<?> pendingSave;

	/**
	 * Initializes the logger, creating directories and loading logs.
	 */
	public synchronized CompletableFuture<Void> initialize(Callable<Filepath> root, String playerName) {
		close();
		Session next = new Session();
		session = next;
		return submit(() -> {
			try {
				Filepath directory = playerDirectory(root.call(), playerName);
				next.logFilePath = directory.joinSegment("monster_monitor_log.json");
				directory.createDirectories();
				loadLog(next);
				next.writable = true;
			} catch (Exception e) {
				log.warn("Failed to initialize Monster Monitor logs for {}", playerName, e);
			}
			return null;
		});
	}

	private synchronized <T> CompletableFuture<T> submit(Supplier<T> task) {
		CompletableFuture<T> result = pendingWork.thenApplyAsync(ignored -> task.get(), executor);
		pendingWork = result.handle((value, error) -> {
			if (error != null) {
				log.warn("Failed to update Monster Monitor logs", error);
			}
			return null;
		});
		return result;
	}

	private Filepath playerDirectory(Filepath root, String name) throws IOException {
		try {
			return root.joinSegment(name);
		} catch (IllegalArgumentException e) {
			Filepath directory = root.joinSegment("player-" + URLEncoder.encode(name, StandardCharsets.UTF_8));
			if (!directory.exists() && root.exists()) {
				try (Stream<Filepath> paths = root.walk(1)) {
					Filepath legacy = paths.filter(path -> !path.isRoot() && path.isDirectory() && path.getFileName().equals(name))
							.findFirst().orElse(null);
					if (legacy != null) {
						legacy.moveTo(directory);
					}
				}
			}
			return directory;
		}
	}

	/**
	 * Loads the NPC log from the file and initializes missing fields for compatibility.
	 */
	private void loadLog(Session current) throws IOException {
		Filepath logFilePath = current.logFilePath;
		if (!logFilePath.exists()) {
			return;
		}

		Map<String, NpcData> loadedLog;
		try (BufferedReader reader = logFilePath.openBufferedReader()) {
			loadedLog = gson.fromJson(reader, LOG_TYPE.getType());
		} catch (JsonParseException e) {
			Filepath backup = logFilePath.getParent().joinSegment("monster_monitor_log." + System.currentTimeMillis() + ".bak");
			logFilePath.copyTo(backup);
			log.warn("Invalid Monster Monitor log backed up to {}", backup, e);
			return;
		}

		if (loadedLog == null) {
			return;
		}
		synchronized (current.npcLog) {
			loadedLog.forEach((npcName, npcData) -> {
				if (npcName != null && npcData != null) {
					npcData.setNpcName(npcName);
					npcData.setTotalKillCount(Math.max(0, npcData.getTotalKillCount()));
					npcData.setKillCountForLimit(Math.max(0, npcData.getKillCountForLimit()));
					npcData.setKillLimit(Math.max(0, npcData.getKillLimit()));
					current.npcLog.put(npcName, npcData);
				}
			});
		}
	}

	/**
	 * Logs the death of an NPC, updating its kill count and queuing a save operation.
	 *
	 * @param npcName the name of the NPC
	 * @return a future containing the updated data, or null if inactive or ignored
	 */
	public synchronized CompletableFuture<NpcData> logDeath(String npcName) {
		Session current = session;
		if (current == null) {
			return CompletableFuture.completedFuture(null);
		}
		return submit(() -> {
			NpcData snapshot;
			synchronized (current.npcLog) {
				NpcData npcData = current.npcLog.computeIfAbsent(npcName, NpcData::new);
				if (npcData.isIgnored()) {
					return null;
				}
				npcData.incrementKillCount();
				current.npcLog.remove(npcName);
				current.npcLog.put(npcName, npcData);
				snapshot = new NpcData(npcData);
			}
			saveLogAsync(current);
			return snapshot;
		});
	}

	/**
	 * Coalesces bursts of changes into a single background save.
	 */
	private synchronized void saveLogAsync(Session current) {
		if (session != current || !current.writable || pendingSave != null) {
			return;
		}
		pendingSave = executor.schedule(() -> {
			synchronized (this) {
				if (session == current) {
					pendingSave = null;
					saveLog();
				}
			}
		}, 250, TimeUnit.MILLISECONDS);
	}

	/**
	 * Saves the NPC log to disk without holding the data lock during file I/O.
	 */
	public synchronized CompletableFuture<Void> saveLog() {
		Session current = session;
		return current == null ? pendingWork : submit(() -> {
			writeLog(current);
			return null;
		});
	}

	private void writeLog(Session current) {
		if (!current.writable) {
			return;
		}
		Filepath destination = current.logFilePath;
		String json;
		synchronized (current.npcLog) {
			json = gson.toJson(current.npcLog, LOG_TYPE.getType());
		}

		Filepath temporary = null;
		try {
			temporary = destination.getParent().createTempFile("monster-monitor-", ".tmp");
			temporary.write(json);
			try {
				temporary.moveTo(destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				temporary.moveTo(destination, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			log.warn("Failed to save Monster Monitor log to {}", destination, e);
		} finally {
			if (temporary != null) {
				try {
					temporary.deleteIfExists();
				} catch (IOException e) {
					log.warn("Failed to remove temporary Monster Monitor log {}", temporary, e);
				}
			}
		}
	}

	/**
	 * Retrieves a snapshot of the current NPC log.
	 */
	public synchronized List<NpcData> getNpcs() {
		if (session == null) {
			return List.of();
		}
		synchronized (session.npcLog) {
			return session.npcLog.values().stream().map(NpcData::new).collect(Collectors.toList());
		}
	}

	public synchronized NpcData getNpcData(String npcName) {
		if (session == null) {
			return null;
		}
		synchronized (session.npcLog) {
			NpcData data = session.npcLog.get(npcName);
			return data == null ? null : new NpcData(data);
		}
	}

	/**
	 * Removes an NPC from the log by name.
	 */
	public CompletableFuture<Void> removeNpcFromLog(String npcName) {
		return updateLog(data -> data.remove(npcName));
	}

	/**
	 * Updates current data under the same lock as kill logging, retaining any intervening kills.
	 */
	public CompletableFuture<Void> updateNpcData(String npcName, Consumer<NpcData> update) {
		return updateLog(data -> update.accept(data.computeIfAbsent(npcName, NpcData::new)));
	}

	private synchronized CompletableFuture<Void> updateLog(Consumer<Map<String, NpcData>> update) {
		Session current = session;
		if (current == null) {
			return CompletableFuture.completedFuture(null);
		}
		return submit(() -> {
			synchronized (current.npcLog) {
				update.accept(current.npcLog);
			}
			saveLogAsync(current);
			return null;
		});
	}

	/**
	 * Clears the active session and queues its final save without blocking shutdown.
	 */
	public synchronized CompletableFuture<Void> close() {
		cancelPendingSave();
		CompletableFuture<Void> saved = saveLog();
		session = null;
		return saved;
	}

	private void cancelPendingSave() {
		if (pendingSave != null) {
			pendingSave.cancel(false);
			pendingSave = null;
		}
	}

	private static class Session {
		private final Map<String, NpcData> npcLog = new LinkedHashMap<>();
		private Filepath logFilePath;
		private boolean writable;
	}
}
