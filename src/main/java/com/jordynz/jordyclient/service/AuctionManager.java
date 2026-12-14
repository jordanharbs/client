package com.jordynz.jordyclient.service;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public class AuctionManager {
    public record PaymentEvent(String payer, double amount, long timestampMs) {}

    // Lazy/deferred initialization so ItemStack does not touch Holder components before registry binding
    private static ItemStack auctionItem = ItemStack.EMPTY;
    private static double minimumBid = 10_000.0;
    private static double estimatedWorth = 100_000.0;
    private static int durationSeconds = 60;
    private static int remainingTicks = 0;
    private static boolean running = false;

    private static String highestBidder = "None";
    private static double highestBid = 0.0;

    private static final List<PaymentEvent> recentPayments = new ArrayList<>();

    // Active on-screen celebration banner state
    private static PaymentEvent activeBanner = null;
    private static int bannerTicksRemaining = 0;

    public static void init() {
        ensureAuctionItem();
    }

    private static void ensureAuctionItem() {
        if (auctionItem == null || auctionItem.isEmpty()) {
            try {
                auctionItem = new ItemStack(Items.DIAMOND_SWORD);
            } catch (Exception ignored) {
                auctionItem = ItemStack.EMPTY;
            }
        }
    }

    public static void tick(Minecraft mc) {
        if (running && remainingTicks > 0) {
            remainingTicks--;
            if (remainingTicks == 0) {
                running = false;
                if (mc.player != null) {
                    mc.player.playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
                }
            }
        }
        if (bannerTicksRemaining > 0) {
            bannerTicksRemaining--;
            if (bannerTicksRemaining == 0) {
                activeBanner = null;
            }
        }
    }

    public static void startAuction(ItemStack item, double minBid, double worth, int seconds) {
        ensureAuctionItem();
        if (item == null || item.isEmpty()) {
            auctionItem = new ItemStack(Items.NETHER_STAR);
        } else {
            auctionItem = item.copy();
        }
        minimumBid = Math.max(1.0, minBid);
        estimatedWorth = Math.max(0.0, worth);
        durationSeconds = Math.max(5, seconds);
        remainingTicks = durationSeconds * 20;
        highestBidder = "None";
        highestBid = 0.0;
        running = true;
    }

    public static void stopAuction() {
        running = false;
        remainingTicks = 0;
    }

    public static void recordIncomingPayment(String payer, double amount) {
        PaymentEvent event = new PaymentEvent(payer, amount, System.currentTimeMillis());
        recentPayments.addFirst(event);
        if (recentPayments.size() > 25) {
            recentPayments.removeLast();
        }

        activeBanner = event;
        bannerTicksRemaining = 110; // 5.5 seconds of animated alert

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0f, 1.15f);
            mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 0.7f, 1.4f);
        }

        if (running && amount >= minimumBid && amount > highestBid) {
            highestBid = amount;
            highestBidder = payer;
            // Anti-snipe +5s if under 10 seconds left
            if (remainingTicks < 200) {
                remainingTicks += 100;
            }
        }
    }

    public static ItemStack getAuctionItem() {
        ensureAuctionItem();
        return auctionItem;
    }

    public static void setAuctionItem(ItemStack stack) {
        if (stack != null && !stack.isEmpty()) auctionItem = stack.copy();
    }

    public static double getMinimumBid() { return minimumBid; }
    public static double getEstimatedWorth() { return estimatedWorth; }
    public static int getDurationSeconds() { return durationSeconds; }
    public static int getRemainingSeconds() { return (remainingTicks + 19) / 20; }
    public static boolean isRunning() { return running; }
    public static String getHighestBidder() { return highestBidder; }
    public static double getHighestBid() { return highestBid; }
    public static List<PaymentEvent> getRecentPayments() { return recentPayments; }
    public static PaymentEvent getActiveBanner() { return activeBanner; }
    public static int getBannerTicksRemaining() { return bannerTicksRemaining; }
}
