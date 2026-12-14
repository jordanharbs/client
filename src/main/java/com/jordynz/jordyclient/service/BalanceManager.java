package com.jordynz.jordyclient.service;

import com.jordynz.jordyclient.JordyClientMod;
import com.jordynz.jordyclient.config.JordyConfig;
import com.jordynz.jordyclient.util.MoneyParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BalanceManager {
    private static final Pattern CHAT_BAL_PATTERN = Pattern.compile(
            "(?:balance|money|bal)\\s*[:\\-]?\\s*\\$?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?\\s*[kKmMbBtT]?)",
            Pattern.CASE_INSENSITIVE
    );

    private static double currentBalance = 0.0;
    private static boolean hasBalance = false;
    private static String sourceLabel = "Waiting for scoreboard or /bal";
    private static int tickCounter = 0;

    public static void init() {
        checkDailyReset();
        if (JordyConfig.data.lastKnownBalance > 0) {
            currentBalance = JordyConfig.data.lastKnownBalance;
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        tickCounter++;
        if (tickCounter % 20 == 0) {
            checkPlayerAndDate(mc);
            readFromSidebarScoreboard(mc);
        }
    }

    private static void checkPlayerAndDate(Minecraft mc) {
        if (mc.player == null) return;
        String uuid = mc.player.getUUID().toString();
        String today = LocalDate.now().toString();
        boolean changed = false;

        if (!uuid.equals(JordyConfig.data.trackedPlayerUuid)) {
            JordyConfig.data.trackedPlayerUuid = uuid;
            JordyConfig.data.dailyStartBalance = -1.0;
            JordyConfig.data.lastKnownBalance = 0.0;
            currentBalance = 0.0;
            hasBalance = false;
            changed = true;
        }

        if (!today.equals(JordyConfig.data.trackedDate)) {
            JordyConfig.data.trackedDate = today;
            JordyConfig.data.dailyStartBalance = hasBalance ? currentBalance : -1.0;
            changed = true;
        }

        if (changed) {
            JordyConfig.save();
        }
    }

    private static void checkDailyReset() {
        String today = LocalDate.now().toString();
        if (!today.equals(JordyConfig.data.trackedDate)) {
            JordyConfig.data.trackedDate = today;
            JordyConfig.data.dailyStartBalance = JordyConfig.data.lastKnownBalance > 0
                    ? JordyConfig.data.lastKnownBalance : -1.0;
            JordyConfig.save();
        }
    }

    public static void readFromSidebarScoreboard(Minecraft mc) {
        if (mc.level == null) return;
        Scoreboard scoreboard = mc.level.getScoreboard();
        Objective sidebar = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return;

        for (PlayerScoreEntry entry : scoreboard.listPlayerScores(sidebar)) {
            if (entry.isHidden()) continue;
            String owner = entry.owner();
            PlayerTeam team = scoreboard.getPlayersTeam(owner);
            Component formatted = PlayerTeam.formatNameForTeam(team, Component.literal(owner));
            String line = MoneyParser.stripFormatting(formatted.getString()).trim();
            String lower = line.toLowerCase(Locale.ROOT);

            if (lower.contains("money") || lower.contains("balance") || lower.contains("bal") || line.contains("$")) {
                double parsed = MoneyParser.parseAmount(line);
                if (parsed >= 0) {
                    updateBalance(parsed, "Scoreboard");
                    return;
                }
            }
        }
    }

    public static boolean onChatMessage(String cleanMessage) {
        String lower = cleanMessage.toLowerCase(Locale.ROOT);
        if (lower.contains("balance") || lower.contains("money") || lower.startsWith("bal")) {
            Matcher m = CHAT_BAL_PATTERN.matcher(cleanMessage);
            if (m.find()) {
                double parsed = MoneyParser.parseAmount(m.group(1));
                if (parsed >= 0) {
                    updateBalance(parsed, "/bal Chat");
                    return true;
                }
            }
        }
        return false;
    }

    public static void adjustFromPayment(double delta, String reason) {
        if (hasBalance) {
            updateBalance(Math.max(0.0, currentBalance + delta), reason);
        }
    }

    public static void updateBalance(double newBalance, String source) {
        currentBalance = newBalance;
        hasBalance = true;
        sourceLabel = source;

        if (JordyConfig.data.dailyStartBalance < 0) {
            JordyConfig.data.dailyStartBalance = newBalance;
        }
        if (Math.abs(JordyConfig.data.lastKnownBalance - newBalance) > 0.001) {
            JordyConfig.data.lastKnownBalance = newBalance;
            JordyConfig.save();
        }
    }

    public static void requestBalCommand() {
        JordyClientMod.sendCommand("bal");
    }

    public static void resetDailyBaseline() {
        JordyConfig.data.trackedDate = LocalDate.now().toString();
        JordyConfig.data.dailyStartBalance = hasBalance ? currentBalance : 0.0;
        JordyConfig.save();
    }

    public static double getCurrentBalance() {
        return currentBalance;
    }

    public static boolean hasBalance() {
        return hasBalance;
    }

    public static double getDailyDelta() {
        if (!hasBalance || JordyConfig.data.dailyStartBalance < 0) return 0.0;
        return currentBalance - JordyConfig.data.dailyStartBalance;
    }

    public static String getSourceLabel() {
        return sourceLabel;
    }
}
