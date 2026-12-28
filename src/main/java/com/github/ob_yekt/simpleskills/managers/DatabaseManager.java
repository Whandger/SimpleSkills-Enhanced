package com.github.ob_yekt.simpleskills.managers;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.Skills;
import net.minecraft.server.MinecraftServer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;

/**
 * Manages the SQLite database for storing player skill data and settings.
 * Added leaderboard queries for skills and total levels.
 */
public class DatabaseManager {
    private static final String DATABASE_NAME = "simpleskills.db";
    private static final List<String> SKILLS = Arrays.stream(Skills.values())
            .map(Skills::getId)
            .toList();
    private static final Set<String> ACTIVE_SKILLS = Set.copyOf(SKILLS);
    /** SQL list of the active skill ids, e.g. 'MINING','WOODCUTTING' (enum names only, safe to inline). */
    private static final String ACTIVE_SKILLS_SQL = SKILLS.stream()
            .map(id -> "'" + id + "'")
            .collect(java.util.stream.Collectors.joining(","));
    private static final List<String> PRAYER_SPECIALIZATIONS = List.of("divine", "unholy", "elementalist");
    private static DatabaseManager instance;
    private Connection connection;
    private Path currentDatabasePath;
    private static final Map<String, Map<String, SkillData>> skillCache = new HashMap<>();
    private static final Map<String, Boolean> ironmanCache = new HashMap<>();
    private static final Map<String, Integer> prestigeCache = new HashMap<>();
    private static final Map<String, Integer> totalLevelCache = new HashMap<>();

    // Custom exception for database errors
    public static class DatabaseException extends RuntimeException {
        public DatabaseException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public record SkillData(int xp, int level) {}

    public record LeaderboardEntry(String playerUuid, String playerName, int level, int xp, int prestige) {}

    private DatabaseManager() {
        // Private constructor for singleton pattern
    }

    public static DatabaseManager getInstance() {
        if (instance == null) {
            instance = new DatabaseManager();
        }
        return instance;
    }

    public void initializeDatabase(MinecraftServer server) {
        Path worldDirectory = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data");
        Path newDatabasePath = worldDirectory.resolve(DATABASE_NAME);

        if (currentDatabasePath != null && currentDatabasePath.equals(newDatabasePath) && isConnectionValid()) {
            return;
        }

        closeConnection();

        try {
            Files.createDirectories(worldDirectory);
            connection = DriverManager.getConnection("jdbc:sqlite:" + newDatabasePath);
            connection.setAutoCommit(true);
            // Enable WAL mode for better write performance
            try (PreparedStatement pragmaStmt = connection.prepareStatement("PRAGMA journal_mode=WAL;")) {
                pragmaStmt.execute();
            }
            currentDatabasePath = newDatabasePath;
            createTables();
            Simpleskills.LOGGER.info("Connected to SQLite database at: {}", newDatabasePath);
        } catch (SQLException | java.io.IOException e) {
            Simpleskills.LOGGER.error("Failed to initialize database at {}.", newDatabasePath, e);
            throw new DatabaseException("Database initialization failed", e);
        }
    }

    private boolean isConnectionValid() {
        try {
            return connection != null && !connection.isClosed() && connection.isValid(5);
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Error checking database connection validity: {}", e.getMessage());
            return false;
        }
    }

    private void createTables() {
        String createPlayersTable = """
        CREATE TABLE IF NOT EXISTS players (
            player_uuid TEXT PRIMARY KEY,
            is_ironman INTEGER DEFAULT 0,
            is_tab_menu_visible INTEGER DEFAULT 1,
            prestige INTEGER DEFAULT 0,
            selected_title_key TEXT DEFAULT NULL,
            crafted_weapon_ranks TEXT DEFAULT '',
            prayer_specialization TEXT DEFAULT 'divine',
            prayer_loadout TEXT DEFAULT '[]',
            prayer_active_slot INTEGER DEFAULT 0,
            angelic_rune_unlocked INTEGER DEFAULT 0,
            seraphim_defeated INTEGER DEFAULT 0
        )
    """;
        String createSkillsTable = """
        CREATE TABLE IF NOT EXISTS player_skills (
            player_uuid TEXT,
            skill_id TEXT,
            xp INTEGER DEFAULT 0,
            level INTEGER DEFAULT 1,
            PRIMARY KEY (player_uuid, skill_id)
        )
    """;
        String createPlayerNamesTable = """
        CREATE TABLE IF NOT EXISTS player_names (
            uuid TEXT,
            name TEXT,
            last_seen INTEGER,
            PRIMARY KEY (uuid, last_seen)
        )
    """;
        String createIndex = """
        CREATE INDEX IF NOT EXISTS idx_player_skills_uuid ON player_skills (player_uuid)
    """;

        try (Statement stmt = connection.createStatement()) {
            stmt.execute(createPlayersTable);
            stmt.execute(createSkillsTable);
            stmt.execute(createPlayerNamesTable);
            stmt.execute(createIndex);
            // Marca de primeira entrada no abismo (trilha da primeira vez)
            try {
                stmt.execute("ALTER TABLE players ADD COLUMN abyss_entered INTEGER DEFAULT 0");
            } catch (SQLException ignored) {
                // Column likely exists; ignore
            }
            // Lightweight migration for older databases missing prestige column
            try {
                stmt.execute("ALTER TABLE players ADD COLUMN prestige INTEGER DEFAULT 0");
            } catch (SQLException ignored) {
                // Column likely exists; ignore
            }
            try {
                stmt.execute("ALTER TABLE players ADD COLUMN selected_title_key TEXT DEFAULT NULL");
            } catch (SQLException ignored) {
                // Column likely exists; ignore
            }
            try {
                stmt.execute("ALTER TABLE players ADD COLUMN crafted_weapon_ranks TEXT DEFAULT ''");
            } catch (SQLException ignored) {
                // Column likely exists; ignore
            }
            try {
                stmt.execute("ALTER TABLE players ADD COLUMN prayer_specialization TEXT DEFAULT 'divine'");
            } catch (SQLException ignored) {
                // Column likely exists; ignore
            }
            try {
                stmt.execute("ALTER TABLE players ADD COLUMN prayer_loadout TEXT DEFAULT '[]'");
            } catch (SQLException ignored) {
                // Column likely exists; ignore
            }
            try {
                stmt.execute("ALTER TABLE players ADD COLUMN prayer_active_slot INTEGER DEFAULT 0");
            } catch (SQLException ignored) {
                // Column likely exists; ignore
            }
            try {
                stmt.execute("ALTER TABLE players ADD COLUMN angelic_rune_unlocked INTEGER DEFAULT 0");
            } catch (SQLException ignored) {
                // Column likely exists; ignore
            }
            try {
                stmt.execute("ALTER TABLE players ADD COLUMN seraphim_defeated INTEGER DEFAULT 0");
            } catch (SQLException ignored) {
                // Column likely exists; ignore
            }
            // Uma roda só para todas as escolas. As colunas por escola (prayer_loadout_<escola> e
            // prayer_active_slot_<escola>) são de versões anteriores: se a coluna atual estiver vazia,
            // ela recebe a roda da escola atual do jogador (ou a primeira preenchida).
            // Summoning replaced Alchemy. Every known player gets a SUMMONING row at level 1; the old ALCHEMY
            // rows are intentionally left untouched (never converted, never deleted, never loaded).
            stmt.execute("INSERT OR IGNORE INTO player_skills (player_uuid, skill_id, xp, level) "
                    + "SELECT player_uuid, 'SUMMONING', 0, 1 FROM players");
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS player_shadows (
                    player_uuid TEXT NOT NULL,
                    mob_id TEXT NOT NULL,
                    appearance TEXT NOT NULL DEFAULT 'void',
                    power REAL NOT NULL DEFAULT 0,
                    max_health REAL NOT NULL DEFAULT 1,
                    attack REAL NOT NULL DEFAULT 0,
                    tier TEXT NOT NULL DEFAULT 'common',
                    mob_level INTEGER NOT NULL DEFAULT 1,
                    wild_variant INTEGER NOT NULL DEFAULT 0,
                    captured_level INTEGER NOT NULL DEFAULT 1,
                    captured_at INTEGER NOT NULL DEFAULT 0,
                    kills INTEGER NOT NULL DEFAULT 0,
                    shadow_rank INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (player_uuid, mob_id)
                )
            """);
            try {
                stmt.execute("ALTER TABLE player_shadows ADD COLUMN mob_level INTEGER NOT NULL DEFAULT 1");
            } catch (SQLException ignored) {
                // Column already exists.
            }
            try {
                stmt.execute("ALTER TABLE player_shadows ADD COLUMN wild_variant INTEGER NOT NULL DEFAULT 0");
            } catch (SQLException ignored) {
                // Column already exists.
            }
            try {
                stmt.execute("ALTER TABLE player_shadows ADD COLUMN wild_powers INTEGER NOT NULL DEFAULT 0");
            } catch (SQLException ignored) {
                // Column already exists.
            }
            try {
                stmt.execute("ALTER TABLE player_shadows ADD COLUMN wild_spell INTEGER NOT NULL DEFAULT -1");
            } catch (SQLException ignored) {
                // Column already exists.
            }
            // Runic Imbuement: per-player rune ability cooldowns (wall-clock end, so they survive relogs and restarts).
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS player_rune_cooldowns (
                    player_uuid TEXT NOT NULL,
                    rune_id TEXT NOT NULL,
                    ends_at INTEGER NOT NULL DEFAULT 0,
                    total_ms INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (player_uuid, rune_id)
                )
            """);
            try {
                stmt.execute("ALTER TABLE players ADD COLUMN equipped_shadow TEXT DEFAULT NULL");
            } catch (SQLException ignored) {
                // Column likely exists; ignore
            }
            for (String id : PRAYER_SPECIALIZATIONS) {
                try {
                    stmt.execute("ALTER TABLE players ADD COLUMN prayer_loadout_" + id + " TEXT DEFAULT NULL");
                } catch (SQLException ignored) {
                    // Column likely exists; ignore
                }
                try {
                    stmt.execute("ALTER TABLE players ADD COLUMN prayer_active_slot_" + id + " INTEGER DEFAULT NULL");
                } catch (SQLException ignored) {
                    // Column likely exists; ignore
                }
            }
            try {
                stmt.execute("UPDATE players SET prayer_loadout = COALESCE("
                        + "CASE prayer_specialization WHEN 'divine' THEN prayer_loadout_divine "
                        + "WHEN 'unholy' THEN prayer_loadout_unholy "
                        + "WHEN 'elementalist' THEN prayer_loadout_elementalist END, "
                        + "prayer_loadout_divine, prayer_loadout_unholy, prayer_loadout_elementalist, '[]') "
                        + "WHERE prayer_loadout IS NULL");
                stmt.execute("UPDATE players SET prayer_active_slot = COALESCE("
                        + "CASE prayer_specialization WHEN 'divine' THEN prayer_active_slot_divine "
                        + "WHEN 'unholy' THEN prayer_active_slot_unholy "
                        + "WHEN 'elementalist' THEN prayer_active_slot_elementalist END, "
                        + "prayer_active_slot_divine, prayer_active_slot_unholy, prayer_active_slot_elementalist, 0) "
                        + "WHERE prayer_active_slot IS NULL");
            } catch (SQLException e) {
                Simpleskills.LOGGER.error("Failed to migrate Prayer loadout: {}", e.getMessage());
            }
            Simpleskills.LOGGER.debug("Created database tables and indexes if they didn't exist.");
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to create database tables or indexes: {}", e.getMessage());
            throw new DatabaseException("Failed to create tables", e);
        }
    }

    public void initializePlayer(String playerUuid) {
        checkConnection();
        String insertPlayerSql = "INSERT OR IGNORE INTO players (player_uuid, is_ironman, is_tab_menu_visible, prestige) VALUES (?, 0, 1, 0)";
        String insertSkillSql = "INSERT OR IGNORE INTO player_skills (player_uuid, skill_id, xp, level) VALUES (?, ?, 0, 1)";

        try {
            connection.setAutoCommit(false);

            try (PreparedStatement playerStmt = connection.prepareStatement(insertPlayerSql)) {
                playerStmt.setString(1, playerUuid);
                playerStmt.executeUpdate();
            }

            try (PreparedStatement skillStmt = connection.prepareStatement(insertSkillSql)) {
                for (String skill : SKILLS) {
                    skillStmt.setString(1, playerUuid);
                    skillStmt.setString(2, skill);
                    skillStmt.executeUpdate();
                }
            }

            connection.commit();
            // Initialize cache with default skills
            Map<String, SkillData> defaultSkills = new HashMap<>();
            for (String skill : SKILLS) {
                defaultSkills.put(skill, new SkillData(0, 1));
            }
            skillCache.put(playerUuid, defaultSkills);
            ironmanCache.put(playerUuid, false);
            prestigeCache.put(playerUuid, 0);
            totalLevelCache.put(playerUuid, SKILLS.size());
            Simpleskills.LOGGER.debug("Initialized player data for UUID: {}", playerUuid);
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException rollbackEx) {
                Simpleskills.LOGGER.error("Failed to rollback transaction: {}", rollbackEx.getMessage());
            }
            Simpleskills.LOGGER.error("Failed to initialize player UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to initialize player", e);
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException e) {
                Simpleskills.LOGGER.error("Failed to restore auto-commit: {}", e.getMessage());
            }
        }
    }

    public void ensurePlayerInitialized(String playerUuid) {
        checkConnection();
        String sql = "SELECT COUNT(*) FROM players WHERE player_uuid = ?";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next() && result.getInt(1) == 0) {
                    initializePlayer(playerUuid);
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to check player initialization for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to check player initialization", e);
        }
    }

    public void updatePlayerName(String playerUuid, String playerName) {
        checkConnection();
        String sql = "INSERT OR REPLACE INTO player_names (uuid, name, last_seen) VALUES (?, ?, ?)";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            statement.setString(2, playerName);
            statement.setLong(3, System.currentTimeMillis() / 1000); // Unix timestamp in seconds
            statement.executeUpdate();
            Simpleskills.LOGGER.debug("Updated player name for UUID {}: {}", playerUuid, playerName);
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to update player name for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to update player name", e);
        }
    }

    public Map<String, SkillData> getAllSkills(String playerUuid) {
        checkConnection();
        if (skillCache.containsKey(playerUuid)) {
            return Collections.unmodifiableMap(skillCache.get(playerUuid));
        }

        Map<String, SkillData> skills = new HashMap<>();
        String sql = "SELECT skill_id, xp, level FROM player_skills WHERE player_uuid = ?";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    String skillId = result.getString("skill_id");
                    // Rows of retired skills (e.g. the old ALCHEMY profession) stay in the database untouched,
                    // but are never loaded into gameplay: they must not count toward totals or prestige.
                    if (!ACTIVE_SKILLS.contains(skillId)) continue;
                    int xp = result.getInt("xp");
                    int level = result.getInt("level");
                    skills.put(skillId, new SkillData(xp, level));
                }
            }
            // Players created before a profession existed (e.g. Summoning) start it at level 1.
            if (!skills.isEmpty()) {
                for (String skill : SKILLS) {
                    skills.putIfAbsent(skill, new SkillData(0, 1));
                }
            }
            skillCache.put(playerUuid, skills);
            return Collections.unmodifiableMap(skills);
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to retrieve skills for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to retrieve skills", e);
        }
    }

    public void savePlayerSkill(String playerUuid, String skillId, int xp, int level) {
        checkConnection();
        String sql = "INSERT OR REPLACE INTO player_skills (player_uuid, skill_id, xp, level) VALUES (?, ?, ?, ?)";

        try {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, playerUuid);
                statement.setString(2, skillId);
                statement.setInt(3, xp);
                statement.setInt(4, level);
                statement.executeUpdate();
            }
            connection.commit();
            // Update cache in-place
            if (skillCache.containsKey(playerUuid)) {
                skillCache.get(playerUuid).put(skillId, new SkillData(xp, level));
                // Update total level cache
                int total = 0;
                for (SkillData data : skillCache.get(playerUuid).values()) {
                    total += data.level();
                }
                totalLevelCache.put(playerUuid, total);
            } else {
                // Lazily initialize partial cache
                Map<String, SkillData> skills = new HashMap<>();
                skills.put(skillId, new SkillData(xp, level));
                skillCache.put(playerUuid, skills);
            }
            Simpleskills.LOGGER.debug("Saved skill {} for UUID {}: {} XP, level {}", skillId, playerUuid, xp, level);
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException rollbackEx) {
                Simpleskills.LOGGER.error("Failed to rollback transaction: {}", rollbackEx.getMessage());
            }
            Simpleskills.LOGGER.error("Failed to save skill {} for UUID {}: {}", skillId, playerUuid, e.getMessage());
            throw new DatabaseException("Failed to save skill data", e);
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException e) {
                Simpleskills.LOGGER.error("Failed to restore auto-commit: {}", e.getMessage());
            }
        }
    }

    public void resetPlayerSkills(String playerUuid) {
        checkConnection();
        String sql = "UPDATE player_skills SET xp = 0, level = 1 WHERE player_uuid = ?";

        try {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, playerUuid);
                statement.executeUpdate();
            }
            connection.commit();
            // Update cache in-place
            if (skillCache.containsKey(playerUuid)) {
                Map<String, SkillData> cachedSkills = skillCache.get(playerUuid);
                for (String skill : SKILLS) {
                    cachedSkills.put(skill, new SkillData(0, 1));
                }
                totalLevelCache.put(playerUuid, SKILLS.size());
            }
            Simpleskills.LOGGER.debug("Reset skills for UUID: {}", playerUuid);
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException rollbackEx) {
                Simpleskills.LOGGER.error("Failed to rollback transaction: {}", rollbackEx.getMessage());
            }
            Simpleskills.LOGGER.error("Failed to reset skills for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to reset skills", e);
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException e) {
                Simpleskills.LOGGER.error("Failed to restore auto-commit: {}", e.getMessage());
            }
        }
    }

    // Prestige API
    public int getPrestige(String playerUuid) {
        checkConnection();
        if (prestigeCache.containsKey(playerUuid)) {
            return prestigeCache.get(playerUuid);
        }
        String sql = "SELECT prestige FROM players WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    int prestige = result.getInt("prestige");
                    prestigeCache.put(playerUuid, prestige);
                    return prestige;
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to get prestige for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to get prestige", e);
        }
        return 0;
    }

    public void setPrestige(String playerUuid, int prestige) {
        checkConnection();
        String sql = "UPDATE players SET prestige = ? WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, prestige);
            statement.setString(2, playerUuid);
            statement.executeUpdate();
            prestigeCache.put(playerUuid, prestige);
            Simpleskills.LOGGER.debug("Set prestige to {} for UUID: {}", prestige, playerUuid);
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to set prestige for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to set prestige", e);
        }
    }

    public boolean hasEnteredAbyss(String playerUuid) {
        checkConnection();
        String sql = "SELECT abyss_entered FROM players WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getInt("abyss_entered") == 1;
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to read abyss entry for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to read abyss entry", e);
        }
    }

    public void markAbyssEntered(String playerUuid) {
        checkConnection();
        ensurePlayerInitialized(playerUuid);
        String sql = "UPDATE players SET abyss_entered = 1 WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            statement.executeUpdate();
            Simpleskills.LOGGER.debug("Marked first abyss entry for UUID: {}", playerUuid);
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to mark abyss entry for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to mark abyss entry", e);
        }
    }

    public void incrementPrestige(String playerUuid) {
        setPrestige(playerUuid, getPrestige(playerUuid) + 1);
    }

    public String getSelectedTitleKey(String playerUuid) {
        checkConnection();
        String sql = "SELECT selected_title_key FROM players WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getString("selected_title_key") : null;
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to get selected title for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to get selected title", e);
        }
    }

    public void setSelectedTitleKey(String playerUuid, String titleKey) {
        checkConnection();
        String sql = "UPDATE players SET selected_title_key = ? WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, titleKey);
            statement.setString(2, playerUuid);
            statement.executeUpdate();
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to set selected title for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to set selected title", e);
        }
    }

    /** Returns the rarity weapon-title achievements permanently earned by a player. */
    public Set<String> getCraftedWeaponRanks(String playerUuid) {
        checkConnection();
        String sql = "SELECT crafted_weapon_ranks FROM players WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return Set.of();
                String stored = result.getString("crafted_weapon_ranks");
                if (stored == null || stored.isBlank()) return Set.of();
                Set<String> ranks = new HashSet<>();
                for (String id : stored.split(",")) {
                    String clean = id.trim().toLowerCase(java.util.Locale.ROOT);
                    if (!clean.isBlank()) ranks.add(clean);
                }
                return Set.copyOf(ranks);
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to get crafted weapon ranks for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to get crafted weapon ranks", e);
        }
    }

    /**
     * Persists a weapon-rarity achievement. Returns true only when this rarity was newly unlocked.
     */
    public boolean unlockCraftedWeaponRank(String playerUuid, String rarityId) {
        checkConnection();
        if (playerUuid == null || rarityId == null || rarityId.isBlank()) return false;
        Set<String> ranks = new HashSet<>(getCraftedWeaponRanks(playerUuid));
        String normalized = rarityId.trim().toLowerCase(java.util.Locale.ROOT);
        if (!ranks.add(normalized)) return false;
        String sql = "UPDATE players SET crafted_weapon_ranks = ? WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, String.join(",", ranks));
            statement.setString(2, playerUuid);
            return statement.executeUpdate() > 0;
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to unlock crafted weapon rank {} for UUID {}: {}", normalized, playerUuid, e.getMessage());
            throw new DatabaseException("Failed to unlock crafted weapon rank", e);
        }
    }

    /** Returns true if the player has unlocked the Angelic Runestone spells and Divine Power title. */
    public boolean hasAngelicRuneUnlocked(String playerUuid) {
        checkConnection();
        if (playerUuid == null || playerUuid.isBlank()) return false;
        String sql = "SELECT angelic_rune_unlocked FROM players WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getInt("angelic_rune_unlocked") != 0;
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to read angelic_rune_unlocked for UUID {}: {}", playerUuid, e.getMessage());
            return false;
        }
    }

    /** Permanently marks the Angelic Runestone as unlocked. Returns true only on the first unlock. */
    public boolean unlockAngelicRune(String playerUuid) {
        checkConnection();
        if (playerUuid == null || playerUuid.isBlank()) return false;
        ensurePlayerInitialized(playerUuid);
        if (hasAngelicRuneUnlocked(playerUuid)) return false;
        String sql = "UPDATE players SET angelic_rune_unlocked = 1 WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            return statement.executeUpdate() > 0;
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to unlock angelic rune for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to unlock angelic rune", e);
        }
    }

    /** Rune ability cooldowns of a player: rune id to {endsAtEpochMs, totalMs}. Expired entries are skipped. */
    public java.util.Map<String, long[]> getRuneCooldowns(String playerUuid) {
        checkConnection();
        java.util.Map<String, long[]> cooldowns = new java.util.HashMap<>();
        if (playerUuid == null || playerUuid.isBlank()) return cooldowns;
        String sql = "SELECT rune_id, ends_at, total_ms FROM player_rune_cooldowns WHERE player_uuid = ? AND ends_at > ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            statement.setLong(2, System.currentTimeMillis());
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    cooldowns.put(result.getString("rune_id"),
                            new long[]{result.getLong("ends_at"), result.getLong("total_ms")});
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to read rune cooldowns for UUID {}: {}", playerUuid, e.getMessage());
        }
        return cooldowns;
    }

    /** Stores one rune ability cooldown. */
    public void setRuneCooldown(String playerUuid, String runeId, long endsAt, long totalMs) {
        checkConnection();
        if (playerUuid == null || playerUuid.isBlank() || runeId == null || runeId.isBlank()) return;
        String sql = "INSERT OR REPLACE INTO player_rune_cooldowns (player_uuid, rune_id, ends_at, total_ms) VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            statement.setString(2, runeId);
            statement.setLong(3, endsAt);
            statement.setLong(4, totalMs);
            statement.executeUpdate();
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to save rune cooldown for UUID {}: {}", playerUuid, e.getMessage());
        }
    }

    /** Returns true if the player has defeated the Celestial Seraphim boss. */
    public boolean hasDefeatedSeraphim(String playerUuid) {
        checkConnection();
        if (playerUuid == null || playerUuid.isBlank()) return false;
        String sql = "SELECT seraphim_defeated FROM players WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getInt("seraphim_defeated") != 0;
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to read seraphim_defeated for UUID {}: {}", playerUuid, e.getMessage());
            return false;
        }
    }

    /** Permanently marks Celestial Seraphim victory (unlocks Astral Alignment spell + title). */
    public boolean unlockSeraphimDefeated(String playerUuid) {
        checkConnection();
        if (playerUuid == null || playerUuid.isBlank()) return false;
        ensurePlayerInitialized(playerUuid);
        if (hasDefeatedSeraphim(playerUuid)) return false;
        String sql = "UPDATE players SET seraphim_defeated = 1 WHERE player_uuid = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            return statement.executeUpdate() > 0;
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to unlock seraphim_defeated for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to unlock seraphim_defeated", e);
        }
    }

    public String getPrayerSpecialization(String playerUuid) {
        checkConnection();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT prayer_specialization FROM players WHERE player_uuid = ?")) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getString("prayer_specialization") : "divine";
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to get Prayer specialization for UUID {}", playerUuid, e);
            throw new DatabaseException("Failed to get Prayer specialization", e);
        }
    }

    public void setPrayerSpecialization(String playerUuid, String specialization) {
        checkConnection();
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE players SET prayer_specialization = ? WHERE player_uuid = ?")) {
            statement.setString(1, specialization);
            statement.setString(2, playerUuid);
            statement.executeUpdate();
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to save Prayer specialization for UUID {}", playerUuid, e);
            throw new DatabaseException("Failed to save Prayer specialization", e);
        }
    }

    /** Roda do jogador (JSON de 8 espaços); "[]" se ainda não foi montada. */
    public String getPrayerLoadout(String playerUuid) {
        checkConnection();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT prayer_loadout FROM players WHERE player_uuid = ?")) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return "[]";
                String value = result.getString("prayer_loadout");
                return value == null ? "[]" : value;
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to get Prayer loadout for UUID {}", playerUuid, e);
            throw new DatabaseException("Failed to get Prayer loadout", e);
        }
    }

    public void setPrayerLoadout(String playerUuid, String loadoutJson) {
        checkConnection();
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE players SET prayer_loadout = ? WHERE player_uuid = ?")) {
            statement.setString(1, loadoutJson);
            statement.setString(2, playerUuid);
            statement.executeUpdate();
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to save Prayer loadout for UUID {}", playerUuid, e);
            throw new DatabaseException("Failed to save Prayer loadout", e);
        }
    }

    /** Espaço selecionado do jogador (0 a PrayerLoadout.SLOTS - 1). */
    public int getPrayerActiveSlot(String playerUuid) {
        checkConnection();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT prayer_active_slot FROM players WHERE player_uuid = ?")) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return 0;
                return Math.max(0, Math.min(com.github.ob_yekt.simpleskills.prayer.PrayerLoadout.SLOTS - 1,
                        result.getInt("prayer_active_slot"))); // NULL vira 0
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to get Prayer active slot for UUID {}", playerUuid, e);
            throw new DatabaseException("Failed to get Prayer active slot", e);
        }
    }

    public void setPrayerActiveSlot(String playerUuid, int slot) {
        checkConnection();
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE players SET prayer_active_slot = ? WHERE player_uuid = ?")) {
            statement.setInt(1, Math.max(0, Math.min(com.github.ob_yekt.simpleskills.prayer.PrayerLoadout.SLOTS - 1, slot)));
            statement.setString(2, playerUuid);
            statement.executeUpdate();
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to save Prayer active slot for UUID {}", playerUuid, e);
            throw new DatabaseException("Failed to save Prayer active slot", e);
        }
    }

    public void setIronmanMode(String playerUuid, boolean isIronman) {
        checkConnection();
        String sql = "UPDATE players SET is_ironman = ? WHERE player_uuid = ?";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, isIronman ? 1 : 0);
            statement.setString(2, playerUuid);
            statement.executeUpdate();
            ironmanCache.put(playerUuid, isIronman);
            Simpleskills.LOGGER.debug("Set Ironman mode to {} for UUID: {}", isIronman, playerUuid);
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to set Ironman mode for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to set Ironman mode", e);
        }
    }

    public boolean isPlayerInIronmanMode(String playerUuid) {
        checkConnection();
        if (ironmanCache.containsKey(playerUuid)) {
            return ironmanCache.get(playerUuid);
        }
        String sql = "SELECT is_ironman FROM players WHERE player_uuid = ?";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    boolean isIronman = result.getInt("is_ironman") == 1;
                    ironmanCache.put(playerUuid, isIronman);
                    return isIronman;
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to check Ironman mode for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to check Ironman mode", e);
        }
        return false;
    }

    public void setTabMenuVisibility(String playerUuid, boolean isVisible) {
        checkConnection();
        String sql = "UPDATE players SET is_tab_menu_visible = ? WHERE player_uuid = ?";

        try {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, isVisible ? 1 : 0);
                statement.setString(2, playerUuid);
                statement.executeUpdate();
                Simpleskills.LOGGER.debug("Set tab menu visibility to {} for UUID: {}", isVisible, playerUuid);
            }
            connection.commit();
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException rollbackEx) {
                Simpleskills.LOGGER.error("Failed to rollback transaction: {}", rollbackEx.getMessage());
            }
            Simpleskills.LOGGER.error("Failed to set tab menu visibility for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to set tab menu visibility", e);
        } finally {
            try {
                connection.setAutoCommit(true);
            } catch (SQLException e) {
                Simpleskills.LOGGER.error("Failed to restore auto-commit: {}", e.getMessage());
            }
        }
    }

    public boolean isTabMenuVisible(String playerUuid) {
        checkConnection();
        String sql = "SELECT is_tab_menu_visible FROM players WHERE player_uuid = ?";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return result.getInt("is_tab_menu_visible") == 1;
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to check tab menu visibility for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to check tab menu visibility", e);
        }
        return true;
    }

    public int getTotalSkillLevel(String playerUuid) {
        checkConnection();
        if (totalLevelCache.containsKey(playerUuid)) {
            return totalLevelCache.get(playerUuid);
        }
        String sql = "SELECT SUM(level) as total_level FROM player_skills WHERE player_uuid = ? AND skill_id IN (" + ACTIVE_SKILLS_SQL + ")";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    int total = result.getInt("total_level");
                    totalLevelCache.put(playerUuid, total);
                    return total;
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to get total skill level for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to get total skill level", e);
        }
        return 0;
    }

    /**
     * Gets all player UUIDs from the database.
     * Used for migration and administrative purposes.
     */
    public List<String> getAllPlayerUuids() {
        checkConnection();
        String sql = "SELECT DISTINCT player_uuid FROM player_skills";
        List<String> playerUuids = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    playerUuids.add(result.getString("player_uuid"));
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to retrieve all player UUIDs: {}", e.getMessage());
            throw new DatabaseException("Failed to retrieve all player UUIDs", e);
        }
        return playerUuids;
    }

    public List<LeaderboardEntry> getSkillLeaderboard(String skillId, int limit) {
        checkConnection();
        String sql = """
        SELECT p.player_uuid, ps.level, ps.xp, COALESCE(n.player_name, p.player_uuid) as player_name, p.prestige
        FROM player_skills ps
        JOIN players p ON ps.player_uuid = p.player_uuid
        LEFT JOIN (
            SELECT uuid, name as player_name
            FROM player_names
            WHERE (uuid, last_seen) IN (
                SELECT uuid, MAX(last_seen)
                FROM player_names
                GROUP BY uuid
            )
        ) n ON p.player_uuid = n.uuid
        WHERE ps.skill_id = ?
        ORDER BY p.prestige DESC, ps.level DESC, ps.xp DESC
        LIMIT ?
    """;

        List<LeaderboardEntry> leaderboard = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, skillId);
            statement.setInt(2, limit);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    String playerUuid = result.getString("player_uuid");
                    String playerName = result.getString("player_name");
                    int level = result.getInt("level");
                    int xp = result.getInt("xp");
                    int prestige = result.getInt("prestige");
                    leaderboard.add(new LeaderboardEntry(playerUuid, playerName, level, xp, prestige));
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to retrieve leaderboard for skill {}: {}", skillId, e.getMessage());
            throw new DatabaseException("Failed to retrieve skill leaderboard", e);
        }
        return leaderboard;
    }

    public List<LeaderboardEntry> getTotalLevelLeaderboard(int limit) {
        checkConnection();
        String sql = """
        SELECT p.player_uuid, SUM(ps.level) as total_level, COALESCE(n.player_name, p.player_uuid) as player_name, p.prestige
        FROM player_skills ps
        JOIN players p ON ps.player_uuid = p.player_uuid
        LEFT JOIN (
            SELECT uuid, name as player_name
            FROM player_names
            WHERE (uuid, last_seen) IN (
                SELECT uuid, MAX(last_seen)
                FROM player_names
                GROUP BY uuid
            )
        ) n ON p.player_uuid = n.uuid
        WHERE ps.skill_id IN (%s)
        GROUP BY p.player_uuid
        ORDER BY p.prestige DESC, total_level DESC
        LIMIT ?
    """.formatted(ACTIVE_SKILLS_SQL);

        List<LeaderboardEntry> leaderboard = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, limit);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    String playerUuid = result.getString("player_uuid");
                    String playerName = result.getString("player_name");
                    int totalLevel = result.getInt("total_level");
                    int prestige = result.getInt("prestige");
                    leaderboard.add(new LeaderboardEntry(playerUuid, playerName, totalLevel, 0, prestige));
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to retrieve total level leaderboard: {}", e.getMessage());
            throw new DatabaseException("Failed to retrieve total level leaderboard", e);
        }
        return leaderboard;
    }

    public List<LeaderboardEntry> getIronmanSkillLeaderboard(String skillId, int limit) {
        checkConnection();
        String sql = """
        SELECT p.player_uuid, ps.level, ps.xp, COALESCE(n.player_name, p.player_uuid) as player_name, p.prestige
        FROM player_skills ps
        JOIN players p ON ps.player_uuid = p.player_uuid
        LEFT JOIN (
            SELECT uuid, name as player_name
            FROM player_names
            WHERE (uuid, last_seen) IN (
                SELECT uuid, MAX(last_seen)
                FROM player_names
                GROUP BY uuid
            )
        ) n ON p.player_uuid = n.uuid
        WHERE ps.skill_id = ? AND p.is_ironman = 1
        ORDER BY p.prestige DESC, ps.level DESC, ps.xp DESC
        LIMIT ?
    """;

        List<LeaderboardEntry> leaderboard = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, skillId);
            statement.setInt(2, limit);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    String playerUuid = result.getString("player_uuid");
                    String playerName = result.getString("player_name");
                    int level = result.getInt("level");
                    int xp = result.getInt("xp");
                    int prestige = result.getInt("prestige");
                    leaderboard.add(new LeaderboardEntry(playerUuid, playerName, level, xp, prestige));
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to retrieve Ironman leaderboard for skill {}: {}", skillId, e.getMessage());
            throw new DatabaseException("Failed to retrieve Ironman skill leaderboard", e);
        }
        return leaderboard;
    }

    public List<LeaderboardEntry> getIronmanTotalLevelLeaderboard(int limit) {
        checkConnection();
        String sql = """
        SELECT p.player_uuid, SUM(ps.level) as total_level, COALESCE(n.player_name, p.player_uuid) as player_name, p.prestige
        FROM player_skills ps
        JOIN players p ON ps.player_uuid = p.player_uuid
        LEFT JOIN (
            SELECT uuid, name as player_name
            FROM player_names
            WHERE (uuid, last_seen) IN (
                SELECT uuid, MAX(last_seen)
                FROM player_names
                GROUP BY uuid
            )
        ) n ON p.player_uuid = n.uuid
        WHERE p.is_ironman = 1 AND ps.skill_id IN (%s)
        GROUP BY p.player_uuid
        ORDER BY p.prestige DESC, total_level DESC
        LIMIT ?
    """.formatted(ACTIVE_SKILLS_SQL);

        List<LeaderboardEntry> leaderboard = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, limit);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    String playerUuid = result.getString("player_uuid");
                    String playerName = result.getString("player_name");
                    int totalLevel = result.getInt("total_level");
                    int prestige = result.getInt("prestige");
                    leaderboard.add(new LeaderboardEntry(playerUuid, playerName, totalLevel, 0, prestige));
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to retrieve Ironman total level leaderboard: {}", e.getMessage());
            throw new DatabaseException("Failed to retrieve Ironman total level leaderboard", e);
        }
        return leaderboard;
    }

    private void reconnectIfNeeded() {
        if (!isConnectionValid() && currentDatabasePath != null) {
            Simpleskills.LOGGER.info("Reconnecting to database at {}", currentDatabasePath);
            closeConnection();
            try {
                connection = DriverManager.getConnection("jdbc:sqlite:" + currentDatabasePath);
                connection.setAutoCommit(true);
                // Re-enable WAL mode after reconnect
                try (PreparedStatement pragmaStmt = connection.prepareStatement("PRAGMA journal_mode=WAL;")) {
                    pragmaStmt.execute();
                }
                createTables();
                Simpleskills.LOGGER.info("Successfully reconnected to the database.");
            } catch (SQLException e) {
                Simpleskills.LOGGER.error("Failed to reconnect to the database: {}", e.getMessage());
                throw new DatabaseException("Database reconnection failed", e);
            }
        }
    }

    private void checkConnection() {
        reconnectIfNeeded();
        if (connection == null) {
            Simpleskills.LOGGER.error("No database connection available.");
            throw new DatabaseException("No database connection available", null);
        }
    }

    // =====================================================================================
    // Summoning: shadow collection
    // =====================================================================================

    public List<com.github.ob_yekt.simpleskills.summoning.ShadowRecord> getShadows(String playerUuid) {
        checkConnection();
        String sql = "SELECT " + SHADOW_COLUMNS + " FROM player_shadows WHERE player_uuid = ? ORDER BY captured_at ASC";
        List<com.github.ob_yekt.simpleskills.summoning.ShadowRecord> out = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            try (ResultSet r = statement.executeQuery()) {
                while (r.next()) {
                    out.add(readShadow(r));
                }
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to load shadows for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to load shadows", e);
        }
        return out;
    }

    public com.github.ob_yekt.simpleskills.summoning.ShadowRecord getShadow(String playerUuid, String mobId) {
        checkConnection();
        String sql = "SELECT " + SHADOW_COLUMNS + " FROM player_shadows WHERE player_uuid = ? AND mob_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, playerUuid);
            statement.setString(2, mobId);
            try (ResultSet r = statement.executeQuery()) {
                return r.next() ? readShadow(r) : null;
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to load shadow {} for UUID {}: {}", mobId, playerUuid, e.getMessage());
            throw new DatabaseException("Failed to load shadow", e);
        }
    }

    private static final String SHADOW_COLUMNS = "mob_id, appearance, power, max_health, attack, tier, mob_level, "
            + "wild_variant, captured_level, captured_at, kills, shadow_rank, wild_powers, wild_spell";

    private static com.github.ob_yekt.simpleskills.summoning.ShadowRecord readShadow(ResultSet r) throws SQLException {
        return new com.github.ob_yekt.simpleskills.summoning.ShadowRecord(
                r.getString("mob_id"), r.getString("appearance"), r.getDouble("power"),
                r.getDouble("max_health"), r.getDouble("attack"), r.getString("tier"),
                r.getInt("mob_level"), r.getInt("wild_variant") != 0,
                r.getInt("captured_level"), r.getLong("captured_at"), r.getInt("kills"), r.getInt("shadow_rank"),
                r.getInt("wild_powers"), r.getInt("wild_spell"));
    }

    /**
     * Adds a new shadow, or absorbs a duplicate into the existing one. Runs as one SQL statement, so two
     * concurrent extractions of the same creature can never create two rows. A duplicate only adds a rank:
     * whether its creature replaces the stored one is the player's choice (see #replaceShadowSpecimen).
     *
     * @return true when the shadow was new, false when it was a duplicate
     */
    public boolean addOrAbsorbShadow(String playerUuid, com.github.ob_yekt.simpleskills.summoning.ShadowRecord record,
                                     int maxRank) {
        checkConnection();
        boolean existed = getShadow(playerUuid, record.mobId()) != null;
        String sql = """
            INSERT INTO player_shadows (player_uuid, mob_id, appearance, power, max_health, attack, tier,
                                        mob_level, wild_variant, captured_level, captured_at, kills, shadow_rank,
                                        wild_powers, wild_spell)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?)
            ON CONFLICT(player_uuid, mob_id) DO UPDATE SET
                shadow_rank = MIN(shadow_rank + 1, ?)
        """;
        try (PreparedStatement s = connection.prepareStatement(sql)) {
            s.setString(1, playerUuid);
            s.setString(2, record.mobId());
            s.setString(3, record.appearance());
            s.setDouble(4, record.power());
            s.setDouble(5, record.maxHealth());
            s.setDouble(6, record.attack());
            s.setString(7, record.tier());
            s.setInt(8, record.mobLevel());
            s.setInt(9, record.wildVariant() ? 1 : 0);
            s.setInt(10, record.capturedLevel());
            s.setLong(11, record.capturedAt());
            s.setInt(12, record.powers());
            s.setInt(13, record.spell());
            s.setInt(14, maxRank);
            s.executeUpdate();
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to store shadow {} for UUID {}: {}", record.mobId(), playerUuid, e.getMessage());
            throw new DatabaseException("Failed to store shadow", e);
        }
        return !existed;
    }

    /** Puts the creature of {@code specimen} into the stored shadow, keeping its rank, kills and appearance. */
    public void replaceShadowSpecimen(String playerUuid, com.github.ob_yekt.simpleskills.summoning.ShadowRecord specimen) {
        checkConnection();
        String sql = "UPDATE player_shadows SET power = ?, max_health = ?, attack = ?, tier = ?, mob_level = ?, "
                + "wild_variant = ?, wild_powers = ?, wild_spell = ? WHERE player_uuid = ? AND mob_id = ?";
        try (PreparedStatement s = connection.prepareStatement(sql)) {
            s.setDouble(1, specimen.power());
            s.setDouble(2, specimen.maxHealth());
            s.setDouble(3, specimen.attack());
            s.setString(4, specimen.tier());
            s.setInt(5, specimen.mobLevel());
            s.setInt(6, specimen.wildVariant() ? 1 : 0);
            s.setInt(7, specimen.powers());
            s.setInt(8, specimen.spell());
            s.setString(9, playerUuid);
            s.setString(10, specimen.mobId());
            s.executeUpdate();
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to replace shadow {} for UUID {}: {}", specimen.mobId(), playerUuid, e.getMessage());
            throw new DatabaseException("Failed to replace shadow", e);
        }
    }

    public void setShadowAppearance(String playerUuid, String mobId, String appearance) {
        executeShadowUpdate("UPDATE player_shadows SET appearance = ? WHERE player_uuid = ? AND mob_id = ?",
                appearance, playerUuid, mobId);
    }

    public void incrementShadowKills(String playerUuid, String mobId) {
        executeShadowUpdate("UPDATE player_shadows SET kills = kills + 1 WHERE player_uuid = ? AND mob_id = ?",
                playerUuid, mobId);
    }

    public String getEquippedShadow(String playerUuid) {
        checkConnection();
        try (PreparedStatement s = connection.prepareStatement("SELECT equipped_shadow FROM players WHERE player_uuid = ?")) {
            s.setString(1, playerUuid);
            try (ResultSet r = s.executeQuery()) {
                return r.next() ? r.getString("equipped_shadow") : null;
            }
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to read equipped shadow for UUID {}: {}", playerUuid, e.getMessage());
            throw new DatabaseException("Failed to read equipped shadow", e);
        }
    }

    public void setEquippedShadow(String playerUuid, String mobId) {
        ensurePlayerInitialized(playerUuid);
        executeShadowUpdate("UPDATE players SET equipped_shadow = ? WHERE player_uuid = ?", mobId, playerUuid);
    }

    private void executeShadowUpdate(String sql, String... args) {
        checkConnection();
        try (PreparedStatement s = connection.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                s.setString(i + 1, args[i]);
            }
            s.executeUpdate();
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Shadow update failed ({}): {}", sql, e.getMessage());
            throw new DatabaseException("Shadow update failed", e);
        }
    }

    private void closeConnection() {
        if (connection != null) {
            try {
                connection.close();
                Simpleskills.LOGGER.debug("Database connection closed.");
            } catch (SQLException e) {
                Simpleskills.LOGGER.error("Failed to close database connection: {}", e.getMessage());
            }
        }
    }

    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                // Run PRAGMA optimize before closing
                try (PreparedStatement optimizeStmt = connection.prepareStatement("PRAGMA optimize;")) {
                    optimizeStmt.execute();
                    Simpleskills.LOGGER.debug("Ran PRAGMA optimize on database.");
                }
            }
            closeConnection();
            currentDatabasePath = null;
            skillCache.clear();
            ironmanCache.clear();
            totalLevelCache.clear();
        } catch (SQLException e) {
            Simpleskills.LOGGER.error("Failed to optimize or close database: {}", e.getMessage());
        }
    }
}
