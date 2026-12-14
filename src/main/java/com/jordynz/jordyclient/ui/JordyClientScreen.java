package com.jordynz.jordyclient.ui;

import com.jordynz.jordyclient.JordyClientMod;
import com.jordynz.jordyclient.config.JordyConfig;
import com.jordynz.jordyclient.service.AuctionManager;
import com.jordynz.jordyclient.service.BalanceManager;
import com.jordynz.jordyclient.service.DonutRegionService;
import com.jordynz.jordyclient.util.MoneyParser;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class JordyClientScreen extends Screen {
    public enum Page {
        MESSAGES("Messages"),
        BALANCE("Balance"),
        RTP("Rtp"),
        TEXT("Text"),
        AUCTIONS("Auctions"),
        TEXTURE_PACKS("Texture Packs"),
        LOOTDROP_FINDER("Lootdrop Finder");

        public final String label;
        Page(String label) { this.label = label; }
    }

    private Page activePage = Page.MESSAGES;

    // Layout bounds
    private int winX, winY, winW, winH;
    private int sideW = 148;
    private int contentX, contentY, contentW, contentH;

    // Messages tab widgets
    private EditBox msgUserBox;
    private EditBox msgBodyBox;
    private int onlineScroll = 0;

    // RTP tab state
    private static final String[] RTP_LABELS = {"East", "West", "Oce", "Eu central", "Eu West", "Asia"};
    private static final String[] RTP_ARGS   = {"east", "west", "oce", "eucentral", "euwest", "asia"};
    private int selectedRegionIdx = 0;
    private boolean regionDropdownOpen = false;

    // Text HUD tab widgets
    private EditBox hudTextInput;
    private EditBox hudScaleInput;
    private int selectedColorIdx = 0;
    private int selectedHudEntryIdx = 0;
    private String draggingHudId = null;
    private int dragOffsetX = 0, dragOffsetY = 0;
    private static final int[] PRESET_COLORS = {
            0xFFFFFFFF, 0xFF38BDF8, 0xFF34D399, 0xFFFACC15, 0xFFF87171, 0xFFC084FC, 0xFFFB923C
    };
    private static final String[] PRESET_COLOR_NAMES = {
            "White", "Aqua", "Emerald", "Gold", "Red", "Purple", "Orange"
    };

    // Auctions tab widgets
    private EditBox auctionItemSearchBox;
    private EditBox auctionMinBox;
    private EditBox auctionWorthBox;
    private EditBox auctionTimerBox;
    private ItemStack selectedAuctionStack = AuctionManager.getAuctionItem();

    // Texture Packs tab state
    private int packScroll = 0;

    // Lootdrop Finder tab widgets
    private EditBox seedInputBox;
    private EditBox biomeDescBox;
    private long activeSeed = 0L;
    private List<DonutRegionService.LootSearchResult> lootResults = new ArrayList<>();
    private DonutRegionService.LootSearchResult highlightedResult = null;

    public JordyClientScreen() {
        super(Component.literal("JordyClient"));
        this.activeSeed = DonutRegionService.parseSeed(JordyConfig.data.lastSeed);
    }

    @Override
    protected void init() {
        super.init();
        this.winW = Math.min(620, this.width - 24);
        this.winH = Math.min(370, this.height - 24);
        this.winX = (this.width - this.winW) / 2;
        this.winY = (this.height - this.winH) / 2;

        this.contentX = winX + sideW + 12;
        this.contentY = winY + 14;
        this.contentW = winW - sideW - 24;
        this.contentH = winH - 28;

        // Sidebar navigation buttons (starts below the Skin + Username + Balance profile card)
        int navStartY = winY + 114;
        int btnH = 22;
        int gap = 4;
        Page[] pages = Page.values();
        for (int i = 0; i < pages.length; i++) {
            final Page p = pages[i];
            int by = navStartY + i * (btnH + gap);
            if (by + btnH > winY + winH - 8) break;
            this.addRenderableWidget(Button.builder(Component.literal(p.label), b -> {
                this.activePage = p;
                this.regionDropdownOpen = false;
                this.rebuildWidgets();
            }).bounds(winX + 10, by, sideW - 20, btnH).build());
        }

        // Dynamic player skin 3D preview widget in the sidebar profile header
        PlayerSkin skin = getLocalPlayerSkin();
        if (skin != null) {
            PlayerSkinWidget skinWidget = new PlayerSkinWidget(
                    36, 54,
                    this.minecraft.getEntityModels(),
                    () -> skin
            );
            skinWidget.setPosition(winX + 12, winY + 12);
            this.addRenderableWidget(skinWidget);
        }

        switch (activePage) {
            case MESSAGES -> initMessagesPage();
            case BALANCE -> initBalancePage();
            case RTP -> initRtpPage();
            case TEXT -> initTextPage();
            case AUCTIONS -> initAuctionsPage();
            case TEXTURE_PACKS -> initTexturePacksPage();
            case LOOTDROP_FINDER -> initLootdropPage();
        }
    }

    private PlayerSkin getLocalPlayerSkin() {
        if (this.minecraft == null || this.minecraft.player == null) return null;
        return this.minecraft.player.getSkin();
    }

    private void initMessagesPage() {
        msgUserBox = new EditBox(this.font, contentX, contentY + 34, 175, 20, Component.literal("Username"));
        msgUserBox.setHint(Component.literal("Online player username..."));
        msgUserBox.setMaxLength(16);
        this.addRenderableWidget(msgUserBox);

        msgBodyBox = new EditBox(this.font, contentX, contentY + 72, contentW - 76, 20, Component.literal("Message"));
        msgBodyBox.setHint(Component.literal("Type message to send..."));
        msgBodyBox.setMaxLength(200);
        this.addRenderableWidget(msgBodyBox);

        this.addRenderableWidget(Button.builder(Component.literal("Send"), b -> {
            String target = msgUserBox.getValue().trim();
            String msg = msgBodyBox.getValue().trim();
            if (!target.isEmpty() && !msg.isEmpty()) {
                JordyClientMod.sendCommand("msg " + target + " " + msg);
                msgBodyBox.setValue("");
            }
        }).bounds(contentX + contentW - 70, contentY + 72, 70, 20).build());

        // Quick-click buttons for online players from the server Tab List
        List<String> onlineNames = getOnlinePlayerNames();
        int cols = 3;
        int btnW = (contentW - (cols - 1) * 6) / cols;
        int startIdx = onlineScroll * cols;
        for (int i = 0; i < 12 && (startIdx + i) < onlineNames.size(); i++) {
            String playerName = onlineNames.get(startIdx + i);
            int col = i % cols;
            int row = i / cols;
            int bx = contentX + col * (btnW + 6);
            int by = contentY + 122 + row * 24;
            this.addRenderableWidget(Button.builder(Component.literal(playerName), b -> {
                msgUserBox.setValue(playerName);
            }).bounds(bx, by, btnW, 20).build());
        }

        if (onlineNames.size() > 12) {
            this.addRenderableWidget(Button.builder(Component.literal("Prev"), b -> {
                if (onlineScroll > 0) { onlineScroll--; rebuildWidgets(); }
            }).bounds(contentX, contentY + 224, 60, 18).build());

            this.addRenderableWidget(Button.builder(Component.literal("Next"), b -> {
                if ((onlineScroll + 1) * 3 + 12 <= onlineNames.size()) { onlineScroll++; rebuildWidgets(); }
            }).bounds(contentX + 66, contentY + 224, 60, 18).build());
        }
    }

    private List<String> getOnlinePlayerNames() {
        List<String> names = new ArrayList<>();
        if (this.minecraft != null && this.minecraft.getConnection() != null) {
            Collection<PlayerInfo> infos = this.minecraft.getConnection().getOnlinePlayers();
            for (PlayerInfo info : infos) {
                if (info.getProfile() != null && info.getProfile().name() != null) {
                    names.add(info.getProfile().name());
                }
            }
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    private void initBalancePage() {
        this.addRenderableWidget(Button.builder(Component.literal("Refresh (/bal)"), b -> {
            BalanceManager.requestBalCommand();
        }).bounds(contentX, contentY + 125, 130, 22).build());

        this.addRenderableWidget(Button.builder(Component.literal("Reset Today's Start"), b -> {
            BalanceManager.resetDailyBaseline();
        }).bounds(contentX + 138, contentY + 125, 145, 22).build());
    }

    private void initRtpPage() {
        int btnW = 190;
        // Main RTP button
        this.addRenderableWidget(Button.builder(Component.literal("RTP (" + RTP_LABELS[selectedRegionIdx] + ")"), b -> {
            JordyClientMod.sendCommand("rtp " + RTP_ARGS[selectedRegionIdx]);
        }).bounds(contentX, contentY + 34, btnW, 24).build());

        // Dropdown selector directly under RTP button
        String arrow = regionDropdownOpen ? " ▲" : " ▼";
        this.addRenderableWidget(Button.builder(Component.literal("Region: " + RTP_LABELS[selectedRegionIdx] + arrow), b -> {
            regionDropdownOpen = !regionDropdownOpen;
            rebuildWidgets();
        }).bounds(contentX, contentY + 62, btnW, 20).build());

        if (regionDropdownOpen) {
            for (int i = 0; i < RTP_LABELS.length; i++) {
                final int idx = i;
                this.addRenderableWidget(Button.builder(Component.literal(RTP_LABELS[i]), b -> {
                    selectedRegionIdx = idx;
                    regionDropdownOpen = false;
                    rebuildWidgets();
                }).bounds(contentX, contentY + 84 + i * 20, btnW, 19).build());
            }
        }

        // RTPQ button on the same RTP page
        this.addRenderableWidget(Button.builder(Component.literal("RTPQ"), b -> {
            JordyClientMod.sendCommand("rtpq");
        }).bounds(contentX + btnW + 18, contentY + 34, 150, 24).build());
    }

    private void initTextPage() {
        hudTextInput = new EditBox(this.font, contentX, contentY + 30, 190, 20, Component.literal("HUD Text"));
        hudTextInput.setHint(Component.literal("Enter on-screen text..."));
        this.addRenderableWidget(hudTextInput);

        hudScaleInput = new EditBox(this.font, contentX + 196, contentY + 30, 48, 20, Component.literal("Size"));
        hudScaleInput.setValue("1.0");
        this.addRenderableWidget(hudScaleInput);

        this.addRenderableWidget(Button.builder(Component.literal("Color: " + PRESET_COLOR_NAMES[selectedColorIdx]), b -> {
            selectedColorIdx = (selectedColorIdx + 1) % PRESET_COLORS.length;
            rebuildWidgets();
        }).bounds(contentX + 250, contentY + 30, 95, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("+ Add Text"), b -> {
            String txt = hudTextInput.getValue().trim();
            if (!txt.isEmpty()) {
                float sc = 1.0f;
                try {
                    sc = Float.parseFloat(hudScaleInput.getValue().trim());
                } catch (NumberFormatException ignored) {}
                int offset = JordyConfig.data.hudTexts.size() * 14;
                JordyConfig.data.hudTexts.add(new JordyConfig.HudTextEntry(
                        UUID.randomUUID().toString(),
                        txt,
                        20,
                        20 + offset,
                        PRESET_COLORS[selectedColorIdx],
                        sc
                ));
                JordyConfig.save();
                hudTextInput.setValue("");
                rebuildWidgets();
            }
        }).bounds(contentX + 351, contentY + 30, 82, 20).build());

        // List existing text entries with color cycle, size +/-, and delete
        List<JordyConfig.HudTextEntry> list = JordyConfig.data.hudTexts;
        for (int i = 0; i < Math.min(6, list.size()); i++) {
            final int idx = i;
            JordyConfig.HudTextEntry entry = list.get(i);
            int rowY = contentY + 74 + i * 24;

            this.addRenderableWidget(Button.builder(Component.literal("Color"), b -> {
                selectedColorIdx = (selectedColorIdx + 1) % PRESET_COLORS.length;
                entry.color = PRESET_COLORS[selectedColorIdx];
                JordyConfig.save();
            }).bounds(contentX + contentW - 148, rowY, 44, 19).build());

            this.addRenderableWidget(Button.builder(Component.literal("-"), b -> {
                entry.scale = Math.max(0.5f, entry.scale - 0.2f);
                JordyConfig.save();
            }).bounds(contentX + contentW - 100, rowY, 22, 19).build());

            this.addRenderableWidget(Button.builder(Component.literal("+"), b -> {
                entry.scale = Math.min(3.5f, entry.scale + 0.2f);
                JordyConfig.save();
            }).bounds(contentX + contentW - 76, rowY, 22, 19).build());

            this.addRenderableWidget(Button.builder(Component.literal("Del"), b -> {
                list.remove(idx);
                JordyConfig.save();
                rebuildWidgets();
            }).bounds(contentX + contentW - 50, rowY, 44, 19).build());
        }
    }

    private void initAuctionsPage() {
        auctionItemSearchBox = new EditBox(this.font, contentX, contentY + 30, 175, 20, Component.literal("Item ID"));
        auctionItemSearchBox.setHint(Component.literal("e.g. netherite_sword, elytra"));
        this.addRenderableWidget(auctionItemSearchBox);

        this.addRenderableWidget(Button.builder(Component.literal("Select Item"), b -> {
            String query = auctionItemSearchBox.getValue().trim().toLowerCase(Locale.ROOT).replace(" ", "_");
            if (!query.isEmpty()) {
                Identifier id = query.contains(":") ? Identifier.parse(query) : Identifier.withDefaultNamespace(query);
                BuiltInRegistries.ITEM.getOptional(id).ifPresent(item -> {
                    selectedAuctionStack = new ItemStack(item);
                    AuctionManager.setAuctionItem(selectedAuctionStack);
                });
            }
        }).bounds(contentX + 181, contentY + 30, 82, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Use Held Item"), b -> {
            if (this.minecraft != null && this.minecraft.player != null) {
                ItemStack held = this.minecraft.player.getMainHandItem();
                if (!held.isEmpty()) {
                    selectedAuctionStack = held.copy();
                    AuctionManager.setAuctionItem(selectedAuctionStack);
                }
            }
        }).bounds(contentX + 269, contentY + 30, 95, 20).build());

        auctionMinBox = new EditBox(this.font, contentX, contentY + 72, 110, 20, Component.literal("Min Bid"));
        auctionMinBox.setValue(String.valueOf((long) AuctionManager.getMinimumBid()));
        this.addRenderableWidget(auctionMinBox);

        auctionWorthBox = new EditBox(this.font, contentX + 120, contentY + 72, 110, 20, Component.literal("Worth"));
        auctionWorthBox.setValue(String.valueOf((long) AuctionManager.getEstimatedWorth()));
        this.addRenderableWidget(auctionWorthBox);

        auctionTimerBox = new EditBox(this.font, contentX + 240, contentY + 72, 85, 20, Component.literal("Timer (s)"));
        auctionTimerBox.setValue(String.valueOf(AuctionManager.getDurationSeconds()));
        this.addRenderableWidget(auctionTimerBox);

        this.addRenderableWidget(Button.builder(Component.literal("Start Stream Auction"), b -> {
            double minBid = Math.max(1.0, MoneyParser.parseAmount(auctionMinBox.getValue()));
            double worth = Math.max(0.0, MoneyParser.parseAmount(auctionWorthBox.getValue()));
            int secs = 60;
            try {
                secs = Integer.parseInt(auctionTimerBox.getValue().trim());
            } catch (NumberFormatException ignored) {}
            AuctionManager.startAuction(selectedAuctionStack, minBid, worth, secs);
        }).bounds(contentX, contentY + 102, 155, 22).build());

        this.addRenderableWidget(Button.builder(Component.literal("Stop Auction"), b -> {
            AuctionManager.stopAuction();
        }).bounds(contentX + 163, contentY + 102, 95, 22).build());

        this.addRenderableWidget(Button.builder(Component.literal("Test Pay Alert"), b -> {
            AuctionManager.recordIncomingPayment("StreamViewer", 25000);
        }).bounds(contentX + 266, contentY + 102, 105, 22).build());
    }

    private void initTexturePacksPage() {
        PackRepository repo = this.minecraft.getResourcePackRepository();
        repo.reload();
        List<Pack> available = new ArrayList<>(repo.getAvailablePacks());
        Collection<String> selectedIds = repo.getSelectedIds();

        int maxRows = 7;
        for (int i = 0; i < maxRows && (packScroll + i) < available.size(); i++) {
            Pack pack = available.get(packScroll + i);
            boolean enabled = selectedIds.contains(pack.getId());
            int rowY = contentY + 34 + i * 26;

            String stateLabel = enabled ? "Enabled [ON]" : "Disabled [OFF]";
            this.addRenderableWidget(Button.builder(Component.literal(stateLabel), b -> {
                toggleResourcePack(pack.getId());
                rebuildWidgets();
            }).bounds(contentX + contentW - 105, rowY, 100, 20).build());
        }

        if (available.size() > maxRows) {
            this.addRenderableWidget(Button.builder(Component.literal("Scroll Up"), b -> {
                if (packScroll > 0) { packScroll--; rebuildWidgets(); }
            }).bounds(contentX, contentY + 225, 80, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Scroll Down"), b -> {
                if (packScroll + maxRows < available.size()) { packScroll++; rebuildWidgets(); }
            }).bounds(contentX + 86, contentY + 225, 80, 20).build());
        }
    }

    private void toggleResourcePack(String packId) {
        PackRepository repo = this.minecraft.getResourcePackRepository();
        List<String> selected = new ArrayList<>(repo.getSelectedIds());
        if (selected.contains(packId)) {
            if (!packId.equals("vanilla")) {
                selected.remove(packId);
            }
        } else {
            selected.add(packId);
        }
        repo.setSelected(selected);
        this.minecraft.options.updateResourcePacks(repo);
    }

    private void initLootdropPage() {
        seedInputBox = new EditBox(this.font, contentX, contentY + 24, 150, 19, Component.literal("World Seed"));
        seedInputBox.setHint(Component.literal("Enter world seed..."));
        seedInputBox.setValue(JordyConfig.data.lastSeed);
        this.addRenderableWidget(seedInputBox);

        this.addRenderableWidget(Button.builder(Component.literal("Load Seed"), b -> {
            JordyConfig.data.lastSeed = seedInputBox.getValue().trim();
            JordyConfig.save();
            activeSeed = DonutRegionService.parseSeed(JordyConfig.data.lastSeed);
        }).bounds(contentX + 155, contentY + 24, 75, 19).build());

        biomeDescBox = new EditBox(this.font, contentX, contentY + 48, 285, 19, Component.literal("Biome Description"));
        biomeDescBox.setHint(Component.literal("e.g. Savanna village next to an ocean"));
        biomeDescBox.setValue(JordyConfig.data.lastBiomeQuery);
        this.addRenderableWidget(biomeDescBox);

        this.addRenderableWidget(Button.builder(Component.literal("Find Coords"), b -> {
            JordyConfig.data.lastSeed = seedInputBox.getValue().trim();
            JordyConfig.data.lastBiomeQuery = biomeDescBox.getValue().trim();
            JordyConfig.save();
            activeSeed = DonutRegionService.parseSeed(JordyConfig.data.lastSeed);
            lootResults = DonutRegionService.searchBiomesAndStructures(activeSeed, JordyConfig.data.lastBiomeQuery);
            highlightedResult = lootResults.isEmpty() ? null : lootResults.getFirst();
        }).bounds(contentX + 290, contentY + 48, 85, 19).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);

        // Main outer window background & border
        graphics.fill(winX, winY, winX + winW, winY + winH, 0xF00D111A);
        graphics.outline(winX, winY, winW, winH, 0xFF334155);

        // Sidebar background
        graphics.fill(winX + 1, winY + 1, winX + sideW, winY + winH - 1, 0xFF131926);
        graphics.verticalLine(winX + sideW, winY, winY + winH, 0xFF283548);

        // Sidebar Profile Header (Skin + Username + DonutSMP Balance)
        String username = (this.minecraft != null && this.minecraft.player != null)
                ? this.minecraft.player.getName().getString() : "Player";
        PlayerSkin skin = getLocalPlayerSkin();
        if (skin != null) {
            PlayerFaceExtractor.extractRenderState(graphics, skin, winX + 54, winY + 14, 16);
        }
        graphics.text(this.font, Component.literal("JORDYCLIENT"), winX + 54, winY + 34, 0xFF818CF8, true);
        graphics.text(this.font, Component.literal(username), winX + 54, winY + 46, 0xFFFFFFFF, true);

        String balText = BalanceManager.hasBalance()
                ? MoneyParser.formatShort(BalanceManager.getCurrentBalance())
                : "Run /bal";
        graphics.text(this.font, Component.literal("Bal: " + balText), winX + 12, winY + 74, 0xFF34D399, true);
        graphics.horizontalLine(winX + 8, winX + sideW - 8, winY + 104, 0xFF283548);

        // Page Header
        graphics.text(this.font, Component.literal("JordyClient > " + activePage.label), contentX, contentY, 0xFFF8FAFC, true);
        graphics.horizontalLine(contentX, contentX + contentW, contentY + 13, 0xFF283548);

        switch (activePage) {
            case MESSAGES -> renderMessagesPage(graphics);
            case BALANCE -> renderBalancePage(graphics);
            case RTP -> renderRtpPage(graphics);
            case TEXT -> renderTextPage(graphics);
            case AUCTIONS -> renderAuctionsPage(graphics);
            case TEXTURE_PACKS -> renderTexturePacksPage(graphics);
            case LOOTDROP_FINDER -> renderLootdropPage(graphics, mouseX, mouseY);
        }
    }

    private void renderMessagesPage(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.literal("Recipient Username (/msg):"), contentX, contentY + 22, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal("Message:"), contentX, contentY + 60, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal("Online Players (Click to select):"), contentX, contentY + 108, 0xFF38BDF8, true);
    }

    private void renderBalancePage(GuiGraphicsExtractor graphics) {
        String current = BalanceManager.hasBalance()
                ? MoneyParser.formatShort(BalanceManager.getCurrentBalance())
                : "Not detected yet (click Refresh /bal)";
        double delta = BalanceManager.getDailyDelta();
        int deltaColor = delta > 0 ? 0xFF34D399 : (delta < 0 ? 0xFFF87171 : 0xFFCBD5E1);

        graphics.fill(contentX, contentY + 24, contentX + contentW, contentY + 112, 0xFF161E2E);
        graphics.outline(contentX, contentY + 24, contentW, 88, 0xFF283548);

        graphics.text(this.font, Component.literal("Current DonutSMP Balance:"), contentX + 12, contentY + 34, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal(current), contentX + 12, contentY + 48, 0xFFFFFFFF, true);

        graphics.text(this.font, Component.literal("Today's Gain / Loss (" + JordyConfig.data.trackedDate + "):"), contentX + 12, contentY + 68, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal(MoneyParser.formatSignedShort(delta)), contentX + 12, contentY + 82, deltaColor, true);
        graphics.text(this.font, Component.literal("Source: " + BalanceManager.getSourceLabel()), contentX + 12, contentY + 97, 0xFF64748B, false);
    }

    private void renderRtpPage(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.literal("Region Teleport (/rtp <region>):"), contentX, contentY + 22, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal("Queue Teleport (/rtpq):"), contentX + 208, contentY + 22, 0xFF94A3B8, false);
    }

    private void renderTextPage(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.literal("Add On-Screen Text (Drag text directly on screen while menu is open!):"), contentX, contentY + 18, 0xFF94A3B8, false);
        List<JordyConfig.HudTextEntry> list = JordyConfig.data.hudTexts;
        if (list.isEmpty()) {
            graphics.text(this.font, Component.literal("No HUD text overlays added yet."), contentX, contentY + 78, 0xFF64748B, false);
        }
        for (int i = 0; i < Math.min(6, list.size()); i++) {
            JordyConfig.HudTextEntry e = list.get(i);
            int rowY = contentY + 79 + i * 24;
            String info = String.format("%s (%.1fx) [%d, %d]", e.text, e.scale, e.x, e.y);
            graphics.text(this.font, Component.literal(info), contentX, rowY, e.color | 0xFF000000, true);
        }
    }

    private void renderAuctionsPage(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.literal("Select Auction Item:"), contentX, contentY + 18, 0xFF94A3B8, false);
        graphics.item(selectedAuctionStack, contentX + contentW - 24, contentY + 32);

        graphics.text(this.font, Component.literal("Min Bid ($):"), contentX, contentY + 60, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal("Est. Worth ($):"), contentX + 120, contentY + 60, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal("Timer (sec):"), contentX + 240, contentY + 60, 0xFF94A3B8, false);

        graphics.text(this.font, Component.literal("Recent Chat Payments ('<user> paid you <amount>'):"), contentX, contentY + 136, 0xFF34D399, true);
        List<AuctionManager.PaymentEvent> payments = AuctionManager.getRecentPayments();
        if (payments.isEmpty()) {
            graphics.text(this.font, Component.literal("No incoming payments detected yet."), contentX, contentY + 152, 0xFF64748B, false);
        } else {
            for (int i = 0; i < Math.min(7, payments.size()); i++) {
                AuctionManager.PaymentEvent pe = payments.get(i);
                String line = "• " + pe.payer() + " paid you " + MoneyParser.formatShort(pe.amount());
                graphics.text(this.font, Component.literal(line), contentX, contentY + 152 + i * 14, 0xFFE2E8F0, false);
            }
        }
    }

    private void renderTexturePacksPage(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.literal("Available Texture Packs (.minecraft/resourcepacks):"), contentX, contentY + 20, 0xFF94A3B8, false);
        PackRepository repo = this.minecraft.getResourcePackRepository();
        List<Pack> available = new ArrayList<>(repo.getAvailablePacks());
        int maxRows = 7;
        for (int i = 0; i < maxRows && (packScroll + i) < available.size(); i++) {
            Pack pack = available.get(packScroll + i);
            int rowY = contentY + 39 + i * 26;
            String title = pack.getTitle().getString();
            if (title.length() > 36) title = title.substring(0, 35) + "...";
            graphics.text(this.font, Component.literal(title), contentX, rowY, 0xFFFFFFFF, true);
        }
    }

    private void renderLootdropPage(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // Render 9x9 DonutSMP Region + Biome Seed Map on the left side of content area
        int mapSize = 180; // 9 cells * 20px each
        int cellPx = 20;
        int mapX = contentX;
        int mapY = contentY + 76;

        // Draw biome + region tint per cell
        for (int r = 0; r < 9; r++) {
            for (int c = 0; c < 9; c++) {
                int cx = mapX + c * cellPx;
                int cy = mapY + r * cellPx;
                int worldX = -225_000 + c * 50_000 + 25_000;
                int worldZ = -225_000 + r * 50_000 + 25_000;

                int biomeCol = DonutRegionService.sampleBiomeColor(activeSeed, worldX, worldZ);
                DonutRegionService.RegionZone zone = DonutRegionService.getZoneAtCell(r, c);

                // Blend biome terrain base with DonutSMP region overlay
                graphics.fill(cx, cy, cx + cellPx, cy + cellPx, biomeCol);
                int translucentRegion = (zone.argbColor & 0x00FFFFFF) | 0x78000000;
                graphics.fill(cx, cy, cx + cellPx, cy + cellPx, translucentRegion);
                graphics.outline(cx, cy, cellPx, cellPx, 0x880F172A);

                int cellNum = DonutRegionService.getCellNumber(r, c);
                graphics.text(this.font, Component.literal(String.valueOf(cellNum)), cx + 3, cy + 6, 0xFFFFFFFF, false);
            }
        }

        // Plot searched Lootdrop coordinates on the map
        for (DonutRegionService.LootSearchResult res : lootResults) {
            int px = mapX + (int) (((res.x() + 225_000.0) / 450_000.0) * mapSize);
            int py = mapY + (int) (((res.z() + 225_000.0) / 450_000.0) * mapSize);
            boolean isPrimary = (res == highlightedResult);
            int pinColor = isPrimary ? 0xFFFF3333 : 0xFFFACC15;
            graphics.fill(px - 3, py - 3, px + 3, py + 3, pinColor);
            graphics.outline(px - 4, py - 4, 8, 8, 0xFF000000);
        }

        // Legend & Search Results panel on the right of the seed map
        int infoX = mapX + mapSize + 10;
        int infoY = mapY;
        graphics.text(this.font, Component.literal("DonutSMP Regions (-225k..+225k)"), infoX, infoY, 0xFF38BDF8, true);

        DonutRegionService.RegionZone[] zones = DonutRegionService.RegionZone.values();
        for (int i = 0; i < zones.length; i++) {
            int ly = infoY + 13 + i * 11;
            graphics.fill(infoX, ly + 1, infoX + 7, ly + 8, zones[i].argbColor);
            graphics.text(this.font, Component.literal(zones[i].displayName), infoX + 10, ly, 0xFFCBD5E1, false);
        }

        int resY = infoY + 86;
        graphics.text(this.font, Component.literal("Matched Lootdrop Coords:"), infoX, resY, 0xFF34D399, true);
        if (lootResults.isEmpty()) {
            graphics.text(this.font, Component.literal("Enter seed + biome & click Find"), infoX, resY + 13, 0xFF64748B, false);
        } else {
            for (int i = 0; i < Math.min(4, lootResults.size()); i++) {
                DonutRegionService.LootSearchResult r = lootResults.get(i);
                String line1 = String.format("#%d [%s] X:%d Z:%d", r.cellNumber(), r.zone().displayName, r.x(), r.z());
                String line2 = "  " + r.matchedFeature() + " (" + r.confidencePercent() + "%)";
                graphics.text(this.font, Component.literal(line1), infoX, resY + 13 + i * 21, 0xFFFFFFFF, false);
                graphics.text(this.font, Component.literal(line2), infoX, resY + 22 + i * 21, 0xFF94A3B8, false);
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mx = event.x();
            double my = event.y();
            for (JordyConfig.HudTextEntry entry : JordyConfig.data.hudTexts) {
                if (!entry.visible) continue;
                int w = (int) (this.font.width(entry.text) * entry.scale) + 8;
                int h = (int) (10 * entry.scale) + 6;
                if (mx >= entry.x - 4 && mx <= entry.x + w && my >= entry.y - 4 && my <= entry.y + h) {
                    draggingHudId = entry.id;
                    dragOffsetX = (int) mx - entry.x;
                    dragOffsetY = (int) my - entry.y;
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggingHudId != null) {
            double mx = event.x();
            double my = event.y();
            for (JordyConfig.HudTextEntry entry : JordyConfig.data.hudTexts) {
                if (entry.id.equals(draggingHudId)) {
                    entry.x = (int) mx - dragOffsetX;
                    entry.y = (int) my - dragOffsetY;
                    return true;
                }
            }
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingHudId != null) {
            draggingHudId = null;
            JordyConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    private double deltaXOrZero() {
        return 0.0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
