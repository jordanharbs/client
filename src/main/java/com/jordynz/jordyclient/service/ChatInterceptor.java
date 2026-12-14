package com.jordynz.jordyclient.service;

import com.jordynz.jordyclient.util.MoneyParser;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChatInterceptor {
    // Matches DonutSMP / Essentials payment formats like:
    // "PlayerName paid you $1,000" or "[DonutSMP] PlayerName paid you 50k"
    private static final Pattern PAID_YOU_PATTERN = Pattern.compile(
            "(?:^|\\]\\s*|\\s)([A-Za-z0-9_]{3,16})\\s+paid\\s+you\\s+\\$?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?\\s*[kKmMbBtT]?)",
            Pattern.CASE_INSENSITIVE
    );

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay && message != null) {
                handleMessage(MoneyParser.stripFormatting(message.getString()));
            }
        });

        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> {
            if (message != null) {
                handleMessage(MoneyParser.stripFormatting(message.getString()));
            }
        });
    }

    private static void handleMessage(String cleanText) {
        if (cleanText == null || cleanText.isBlank()) return;

        // 1. Check /bal output
        BalanceManager.onChatMessage(cleanText);

        // 2. Check incoming payments: "(username) paid you (amount)"
        Matcher payMatcher = PAID_YOU_PATTERN.matcher(cleanText);
        if (payMatcher.find()) {
            String payer = payMatcher.group(1);
            double amount = MoneyParser.parseAmount(payMatcher.group(2));
            if (amount > 0) {
                AuctionManager.recordIncomingPayment(payer, amount);
                BalanceManager.adjustFromPayment(amount, "Paid by " + payer);
            }
        }
    }
}
