package com.jordynz.jordyclient.hud;

import com.jordynz.jordyclient.config.JordyConfig;
import com.jordynz.jordyclient.service.AuctionManager;
import com.jordynz.jordyclient.util.MoneyParser;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public class JordyHudOverlay {
    private static int animTick = 0;

    public static void tick() {
        animTick++;
    }

    public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;

        // 1. Render custom user HUD text overlays
        for (JordyConfig.HudTextEntry entry : JordyConfig.data.hudTexts) {
            if (!entry.visible || entry.text == null || entry.text.isEmpty()) continue;
            graphics.pose().pushMatrix();
            graphics.pose().translate((float) entry.x, (float) entry.y);
            float sc = Math.max(0.5f, Math.min(4.0f, entry.scale));
            graphics.pose().scale(sc, sc);
            graphics.text(mc.font, Component.literal(entry.text), 0, 0, entry.color | 0xFF000000, true);
            graphics.pose().popMatrix();
        }

        // 2. Render active Stream Auction widget on screen
        if (JordyConfig.data.showAuctionHud && AuctionManager.isRunning()) {
            int x = JordyConfig.data.auctionHudX;
            int y = JordyConfig.data.auctionHudY;
            int w = 175;
            int h = 64;

            // Dark sleek card background + neon accent border
            graphics.fill(x, y, x + w, y + h, 0xCC10131C);
            graphics.outline(x, y, w, h, 0xFF6366F1);
            graphics.fill(x, y, x + w, y + 3, 0xFF818CF8);

            // Item icon + title
            graphics.renderItem(AuctionManager.getAuctionItem(), x + 8, y + 10);
            String itemName = AuctionManager.getAuctionItem().getHoverName().getString();
            if (itemName.length() > 18) itemName = itemName.substring(0, 17) + "...";
            graphics.text(mc.font, Component.literal("AUCTION: " + itemName), x + 28, y + 9, 0xFFFFFFFF, true);

            // Timer
            int secs = AuctionManager.getRemainingSeconds();
            int timerColor = secs <= 10 ? 0xFFFF5555 : 0xFF55FF55;
            graphics.text(mc.font, Component.literal("Time: " + secs + "s"), x + 28, y + 20, timerColor, true);

            // Min & Worth
            String meta = "Min: " + MoneyParser.formatShort(AuctionManager.getMinimumBid())
                    + " | Worth: " + MoneyParser.formatShort(AuctionManager.getEstimatedWorth());
            graphics.text(mc.font, Component.literal(meta), x + 8, y + 36, 0xFFCBD5E1, false);

            // Top Bidder
            String leader = AuctionManager.getHighestBid() > 0
                    ? "Top: " + AuctionManager.getHighestBidder() + " (" + MoneyParser.formatShort(AuctionManager.getHighestBid()) + ")"
                    : "Top Bid: Waiting for /pay...";
            graphics.text(mc.font, Component.literal(leader), x + 8, y + 49, 0xFFFACC15, true);
        }

        // 3. Animated Payment Alert Banner when someone pays you
        AuctionManager.PaymentEvent banner = AuctionManager.getActiveBanner();
        if (JordyConfig.data.showPaymentPopups && banner != null && AuctionManager.getBannerTicksRemaining() > 0) {
            int sw = graphics.guiWidth();
            int bw = 220;
            int bh = 38;
            int bx = (sw - bw) / 2;

            // Smooth slide-in/out animation
            int rem = AuctionManager.getBannerTicksRemaining();
            float slide = rem > 95 ? (110 - rem) / 15.0f : (rem < 15 ? rem / 15.0f : 1.0f);
            int by = (int) (-bh + slide * (bh + 18));

            // Pulsing gold/emerald border effect
            int pulse = (animTick % 10 < 5) ? 0xFF10B981 : 0xFFFACC15;
            graphics.fill(bx, by, bx + bw, by + bh, 0xE60F172A);
            graphics.outline(bx, by, bw, bh, pulse);
            graphics.fill(bx, by, bx + 4, by + bh, 0xFF10B981);

            String title = "PAYMENT RECEIVED!";
            String sub = banner.payer() + " paid you " + MoneyParser.formatShort(banner.amount());
            graphics.text(mc.font, Component.literal(title), bx + 12, by + 7, 0xFF34D399, true);
            graphics.text(mc.font, Component.literal(sub), bx + 12, by + 20, 0xFFFFFFFF, true);
        }
    }
}
