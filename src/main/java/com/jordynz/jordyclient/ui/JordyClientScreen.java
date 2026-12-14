package com.jordynz.jordyclient.ui;

import com.jordynz.jordyclient.JordyClientMod;
import com.jordynz.jordyclient.config.JordyConfig;
import com.jordynz.jordyclient.service.AuctionManager;
import com.jordynz.jordyclient.service.BalanceManager;
import com.jordynz.jordyclient.service.DonutRegionService;
import com.jordynz.jordyclient.util.MoneyParser;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class JordyClientScreen extends Screen {
    public enum Tab {
        MESSAGES("Messages"),
        BALANCE("Balance"),
        RTP("Rtp"),
        TEXT("Text"),
        AUCTIONS("Auctions"),
        TEXTURE_PACKS("Texture Packs"),
        LOOTDROP_FINDER("Lootdrop Finder");

        public final String title;
        Tab(String title) {
            this.title = title;
        }
    }

    private static final Identifier REGIONS_IMAGE =
            Identifier.fromNamespaceAndPath(JordyClientMod.MOD_ID, "textures/gui/donut_regions.png");

    private Tab activeTab = Tab.MESSAGES;

    // Layout bounds
    private int panelX, panelY, panelW, panelH;
    private int navW = 160;
    private int bodyX, bodyY, bodyW, bodyH;

    // Messages tab state
    private EditBox msgTargetBox;
    private EditBox msgTextBox;
    private int playerPage = 0;

    // RTP tab state
    private static final String[] RTP_REGIONS = {"East", "West", "Oce", "Eu central", "Eu West", "Asia"};
    private static final String[] RTP_COMMANDS = {"east", "west", "oce", "eucentral", "euwest", "asia"};
    private int selectedRtpIndex = 0;
    private boolean rtpDropdownExpanded = false;

    // Text HUD tab state
    private EditBox newTextBox;
    private EditBox newScaleBox;
    private int colorIndex = 0;
    private String draggedOverlayId = null;
    private int dragDx = 0, dragDy = 0;
    private static final int[] SWATCH_COLORS = {
            0xFFFFFFFF, 0xFF38BDF8, 0xFF34D399, 0xFFFACC15, 0xFFF87171, 0xFFC084FC, 0xFFFB923C
    };
    private static final String[] SWATCH_NAMES = {
            "White", "Cyan", "Emerald", "Gold", "Red", "Violet", "Orange"
    };

    // Auctions tab state
    private EditBox itemSearchBox;
    private EditBox minBidBox;
    private EditBox worthBox;
    private EditBox timerBox;
    private ItemStack currentAuctionStack = ItemStack.EMPTY;

    // Texture Packs tab state
    private int packPage = 0;

    // Lootdrop Finder & Interactive Region/Seed Map state
    private EditBox seedBox;
    private EditBox biomeSearchBox;
    private long parsedSeed = 0L;
    private boolean drawRegionsPhoto = true;
    private boolean drawBiomeCells = true;
    private int pickedRow = 0;
    private int pickedCol = 0;
    private boolean hasPickedCell = false;
    private int gridX, gridY, gridSize;
    private List<DonutRegionService.LootSearchResult> searchMatches = new ArrayList<>();
    private DonutRegionService.LootSearchResult topMatch = null;

    public JordyClientScreen() {
        super(Component.literal("JordyClient"));
        this.parsedSeed = DonutRegionService.parseSeed(JordyConfig.data.lastSeed);
    }

    @Override
    public void renderBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // Intentionally empty: we draw our own full-screen dark scrim & window inside extractRenderState
        // so vanilla blur/background never overlaps or obscures UI elements.
    }

    @Override
    protected void init() {
        super.init();
        if (currentAuctionStack == null || currentAuctionStack.isEmpty()) {
            currentAuctionStack = AuctionManager.getAuctionItem();
        }

        this.panelW = Math.min(680, this.width - 16);
        this.panelH = Math.min(404, this.height - 16);
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;

        this.bodyX = panelX + navW + 14;
        this.bodyY = panelY + 14;
        this.bodyW = panelW - navW - 28;
        this.bodyH = panelH - 28;

        // Left sidebar navigation buttons (all 7 tabs)
        int navY = panelY + 114;
        int navBtnH = 25;
        Tab[] allTabs = Tab.values();
        for (int i = 0; i < allTabs.length; i++) {
            final Tab t = allTabs[i];
            int by = navY + i * (navBtnH + 4);
            String label = (t == activeTab) ? ("▶  " + t.title) : ("   " + t.title);
            this.addRenderableWidget(Button.builder(Component.literal(label), btn -> {
                this.activeTab = t;
                this.rtpDropdownExpanded = false;
                this.rebuildWidgets();
            }).bounds(panelX + 10, by, navW - 20, navBtnH).build());
        }

        // Player 3D model preview in top-left sidebar
        PlayerSkin skin = getPlayerSkin();
        if (skin != null && this.minecraft != null) {
            PlayerSkinWidget model = new PlayerSkinWidget(30, 46, this.minecraft.getEntityModels(), () -> skin);
            model.setPosition(panelX + 12, panelY + 12);
            this.addRenderableWidget(model);
        }

        switch (activeTab) {
            case MESSAGES -> setupMessages();
            case BALANCE -> setupBalance();
            case RTP -> setupRtp();
            case TEXT -> setupText();
            case AUCTIONS -> setupAuctions();
            case TEXTURE_PACKS -> setupTexturePacks();
            case LOOTDROP_FINDER -> setupLootdropFinder();
        }
    }

    private PlayerSkin getPlayerSkin() {
        if (this.minecraft == null || this.minecraft.player == null) return null;
        return this.minecraft.player.getSkin();
    }

    private void setupMessages() {
        msgTargetBox = new EditBox(this.font, bodyX, bodyY + 34, 210, 20, Component.literal("Recipient"));
        msgTargetBox.setHint(Component.literal("Player username..."));
        msgTargetBox.setMaxLength(16);
        this.addRenderableWidget(msgTargetBox);

        msgTextBox = new EditBox(this.font, bodyX, bodyY + 74, bodyW - 84, 20, Component.literal("Message"));
        msgTextBox.setHint(Component.literal("Type message to send via /msg..."));
        msgTextBox.setMaxLength(200);
        this.addRenderableWidget(msgTextBox);

        this.addRenderableWidget(Button.builder(Component.literal("Send /msg"), btn -> {
            String target = msgTargetBox.getValue().trim();
            String text = msgTextBox.getValue().trim();
            if (!target.isEmpty() && !text.isEmpty()) {
                JordyClientMod.sendCommand("msg " + target + " " + text);
                msgTextBox.setValue("");
            }
        }).bounds(bodyX + bodyW - 76, bodyY + 74, 76, 20).build());

        List<String> online = getOnlinePlayers();
        int cols = 3;
        int cellW = (bodyW - (cols - 1) * 6) / cols;
        int start = playerPage * 12;
        for (int i = 0; i < 12 && (start + i) < online.size(); i++) {
            String name = online.get(start + i);
            int c = i % cols;
            int r = i / cols;
            this.addRenderableWidget(Button.builder(Component.literal(name), btn -> msgTargetBox.setValue(name))
                    .bounds(bodyX + c * (cellW + 6), bodyY + 128 + r * 24, cellW, 20).build());
        }

        if (online.size() > 12) {
            this.addRenderableWidget(Button.builder(Component.literal("Prev"), btn -> {
                if (playerPage > 0) { playerPage--; rebuildWidgets(); }
            }).bounds(bodyX, bodyY + 232, 60, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("Next"), btn -> {
                if ((playerPage + 1) * 12 < online.size()) { playerPage++; rebuildWidgets(); }
            }).bounds(bodyX + 66, bodyY + 232, 60, 18).build());
        }
    }

    private List<String> getOnlinePlayers() {
        List<String> out = new ArrayList<>();
        if (this.minecraft != null && this.minecraft.getConnection() != null) {
            for (PlayerInfo info : this.minecraft.getConnection().getOnlinePlayers()) {
                if (info.getProfile() != null && info.getProfile().name() != null) {
                    out.add(info.getProfile().name());
                }
            }
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    private void setupBalance() {
        this.addRenderableWidget(Button.builder(Component.literal("Run /bal"), btn -> BalanceManager.requestBalCommand())
                .bounds(bodyX, bodyY + 134, 120, 22).build());
        this.addRenderableWidget(Button.builder(Component.literal("Reset Daily Delta"), btn -> BalanceManager.resetDailyBaseline())
                .bounds(bodyX + 128, bodyY + 134, 145, 22).build());
    }

    private void setupRtp() {
        this.addRenderableWidget(Button.builder(Component.literal("RTP: " + RTP_REGIONS[selectedRtpIndex]), btn ->
                JordyClientMod.sendCommand("rtp " + RTP_COMMANDS[selectedRtpIndex]))
                .bounds(bodyX, bodyY + 34, 210, 24).build());

        String caret = rtpDropdownExpanded ? " ▲" : " ▼";
        this.addRenderableWidget(Button.builder(Component.literal("Region: " + RTP_REGIONS[selectedRtpIndex] + caret), btn -> {
            rtpDropdownExpanded = !rtpDropdownExpanded;
            rebuildWidgets();
        }).bounds(bodyX, bodyY + 64, 210, 20).build());

        if (rtpDropdownExpanded) {
            for (int i = 0; i < RTP_REGIONS.length; i++) {
                final int idx = i;
                this.addRenderableWidget(Button.builder(Component.literal(RTP_REGIONS[i]), btn -> {
                    selectedRtpIndex = idx;
                    rtpDropdownExpanded = false;
                    rebuildWidgets();
                }).bounds(bodyX, bodyY + 86 + i * 20, 210, 19).build());
            }
        }

        this.addRenderableWidget(Button.builder(Component.literal("RTPQ"), btn -> JordyClientMod.sendCommand("rtpq"))
                .bounds(bodyX + 226, bodyY + 34, 150, 24).build());
    }

    private void setupText() {
        newTextBox = new EditBox(this.font, bodyX, bodyY + 32, 190, 20, Component.literal("HUD String"));
        newTextBox.setHint(Component.literal("Overlay text..."));
        this.addRenderableWidget(newTextBox);

        newScaleBox = new EditBox(this.font, bodyX + 196, bodyY + 32, 46, 20, Component.literal("Scale"));
        newScaleBox.setValue("1.0");
        this.addRenderableWidget(newScaleBox);

        this.addRenderableWidget(Button.builder(Component.literal(SWATCH_NAMES[colorIndex]), btn -> {
            colorIndex = (colorIndex + 1) % SWATCH_COLORS.length;
            rebuildWidgets();
        }).bounds(bodyX + 248, bodyY + 32, 82, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Add HUD"), btn -> {
            String t = newTextBox.getValue().trim();
            if (!t.isEmpty()) {
                float sc = 1.0f;
                try { sc = Float.parseFloat(newScaleBox.getValue().trim()); } catch (NumberFormatException ignored) {}
                JordyConfig.data.hudTexts.add(new JordyConfig.HudTextEntry(
                        UUID.randomUUID().toString(), t, 20, 24 + JordyConfig.data.hudTexts.size() * 14,
                        SWATCH_COLORS[colorIndex], sc
                ));
                JordyConfig.save();
                newTextBox.setValue("");
                rebuildWidgets();
            }
        }).bounds(bodyX + 336, bodyY + 32, 80, 20).build());

        List<JordyConfig.HudTextEntry> entries = JordyConfig.data.hudTexts;
        for (int i = 0; i < Math.min(7, entries.size()); i++) {
            final int idx = i;
            JordyConfig.HudTextEntry entry = entries.get(i);
            int y = bodyY + 76 + i * 24;

            this.addRenderableWidget(Button.builder(Component.literal("Color"), btn -> {
                colorIndex = (colorIndex + 1) % SWATCH_COLORS.length;
                entry.color = SWATCH_COLORS[colorIndex];
                JordyConfig.save();
            }).bounds(bodyX + bodyW - 144, y, 44, 19).build());

            this.addRenderableWidget(Button.builder(Component.literal("-"), btn -> {
                entry.scale = Math.max(0.5f, entry.scale - 0.2f);
                JordyConfig.save();
            }).bounds(bodyX + bodyW - 96, y, 22, 19).build());

            this.addRenderableWidget(Button.builder(Component.literal("+"), btn -> {
                entry.scale = Math.min(3.5f, entry.scale + 0.2f);
                JordyConfig.save();
            }).bounds(bodyX + bodyW - 70, y, 22, 19).build());

            this.addRenderableWidget(Button.builder(Component.literal("Del"), btn -> {
                entries.remove(idx);
                JordyConfig.save();
                rebuildWidgets();
            }).bounds(bodyX + bodyW - 44, y, 44, 19).build());
        }
    }

    private void setupAuctions() {
        itemSearchBox = new EditBox(this.font, bodyX, bodyY + 32, 175, 20, Component.literal("Item"));
        itemSearchBox.setHint(Component.literal("minecraft:elytra or diamond_sword"));
        this.addRenderableWidget(itemSearchBox);

        this.addRenderableWidget(Button.builder(Component.literal("Set Item"), btn -> {
            String q = itemSearchBox.getValue().trim().toLowerCase(Locale.ROOT).replace(' ', '_');
            if (!q.isEmpty()) {
                Identifier id = q.contains(":") ? Identifier.parse(q) : Identifier.withDefaultNamespace(q);
                BuiltInRegistries.ITEM.getOptional(id).ifPresent(item -> {
                    currentAuctionStack = new ItemStack(item);
                    AuctionManager.setAuctionItem(currentAuctionStack);
                });
            }
        }).bounds(bodyX + 181, bodyY + 32, 82, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Held Item"), btn -> {
            if (this.minecraft != null && this.minecraft.player != null && !this.minecraft.player.getMainHandItem().isEmpty()) {
                currentAuctionStack = this.minecraft.player.getMainHandItem().copy();
                AuctionManager.setAuctionItem(currentAuctionStack);
            }
        }).bounds(bodyX + 269, bodyY + 32, 82, 20).build());

        minBidBox = new EditBox(this.font, bodyX, bodyY + 74, 114, 20, Component.literal("Min Bid"));
        minBidBox.setValue(String.valueOf((long) AuctionManager.getMinimumBid()));
        this.addRenderableWidget(minBidBox);

        worthBox = new EditBox(this.font, bodyX + 122, bodyY + 74, 114, 20, Component.literal("Worth"));
        worthBox.setValue(String.valueOf((long) AuctionManager.getEstimatedWorth()));
        this.addRenderableWidget(worthBox);

        timerBox = new EditBox(this.font, bodyX + 244, bodyY + 74, 88, 20, Component.literal("Seconds"));
        timerBox.setValue(String.valueOf(AuctionManager.getDurationSeconds()));
        this.addRenderableWidget(timerBox);

        this.addRenderableWidget(Button.builder(Component.literal("Start Auction"), btn -> {
            double minB = Math.max(1.0, MoneyParser.parseAmount(minBidBox.getValue()));
            double wth = Math.max(0.0, MoneyParser.parseAmount(worthBox.getValue()));
            int secs = 60;
            try { secs = Integer.parseInt(timerBox.getValue().trim()); } catch (NumberFormatException ignored) {}
            AuctionManager.startAuction(currentAuctionStack, minB, wth, secs);
        }).bounds(bodyX, bodyY + 104, 134, 22).build());

        this.addRenderableWidget(Button.builder(Component.literal("Stop"), btn -> AuctionManager.stopAuction())
                .bounds(bodyX + 140, bodyY + 104, 64, 22).build());

        this.addRenderableWidget(Button.builder(Component.literal("Test Pay Alert"), btn ->
                AuctionManager.recordIncomingPayment("StreamViewer", 25000))
                .bounds(bodyX + 210, bodyY + 104, 114, 22).build());
    }

    private void setupTexturePacks() {
        if (this.minecraft == null) return;
        PackRepository repo = this.minecraft.getResourcePackRepository();
        repo.reload();
        List<Pack> packs = new ArrayList<>(repo.getAvailablePacks());
        Collection<String> active = repo.getSelectedIds();

        int visibleCount = 8;
        for (int i = 0; i < visibleCount && (packPage * visibleCount + i) < packs.size(); i++) {
            Pack pack = packs.get(packPage * visibleCount + i);
            boolean isOn = active.contains(pack.getId());
            int y = bodyY + 32 + i * 26;
            this.addRenderableWidget(Button.builder(Component.literal(isOn ? "ENABLED" : "DISABLED"), btn -> {
                togglePack(pack.getId());
                rebuildWidgets();
            }).bounds(bodyX + bodyW - 76, y, 76, 20).build());
        }

        if (packs.size() > visibleCount) {
            this.addRenderableWidget(Button.builder(Component.literal("Prev"), btn -> {
                if (packPage > 0) { packPage--; rebuildWidgets(); }
            }).bounds(bodyX, bodyY + 244, 58, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("Next"), btn -> {
                if ((packPage + 1) * visibleCount < packs.size()) { packPage++; rebuildWidgets(); }
            }).bounds(bodyX + 64, bodyY + 244, 58, 18).build());
        }
    }

    private void togglePack(String id) {
        if (this.minecraft == null) return;
        PackRepository repo = this.minecraft.getResourcePackRepository();
        List<String> selected = new ArrayList<>(repo.getSelectedIds());
        if (selected.contains(id)) {
            if (!id.equals("vanilla")) selected.remove(id);
        } else {
            selected.add(id);
        }
        repo.setSelected(selected);
        this.minecraft.options.updateResourcePacks(repo);
    }

    private void setupLootdropFinder() {
        seedBox = new EditBox(this.font, bodyX, bodyY + 20, 146, 18, Component.literal("Seed"));
        seedBox.setHint(Component.literal("World seed..."));
        seedBox.setValue(JordyConfig.data.lastSeed);
        this.addRenderableWidget(seedBox);

        this.addRenderableWidget(Button.builder(Component.literal("Apply Seed"), btn -> {
            JordyConfig.data.lastSeed = seedBox.getValue().trim();
            JordyConfig.save();
            parsedSeed = DonutRegionService.parseSeed(JordyConfig.data.lastSeed);
        }).bounds(bodyX + 151, bodyY + 20, 74, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal(drawRegionsPhoto ? "Map Photo: ON" : "Map Photo: OFF"), btn -> {
            drawRegionsPhoto = !drawRegionsPhoto;
            rebuildWidgets();
        }).bounds(bodyX + 230, bodyY + 20, 92, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal(drawBiomeCells ? "Biomes: ON" : "Biomes: OFF"), btn -> {
            drawBiomeCells = !drawBiomeCells;
            rebuildWidgets();
        }).bounds(bodyX + 327, bodyY + 20, 76, 18).build());

        biomeSearchBox = new EditBox(this.font, bodyX, bodyY + 42, bodyW - 96, 18, Component.literal("Biome / Structure"));
        biomeSearchBox.setHint(Component.literal("e.g. Savanna village near ocean"));
        biomeSearchBox.setValue(JordyConfig.data.lastBiomeQuery);
        this.addRenderableWidget(biomeSearchBox);

        this.addRenderableWidget(Button.builder(Component.literal("Search Seed"), btn -> {
            JordyConfig.data.lastSeed = seedBox.getValue().trim();
            JordyConfig.data.lastBiomeQuery = biomeSearchBox.getValue().trim();
            JordyConfig.save();
            parsedSeed = DonutRegionService.parseSeed(JordyConfig.data.lastSeed);
            searchMatches = DonutRegionService.searchBiomesAndStructures(parsedSeed, JordyConfig.data.lastBiomeQuery);
            topMatch = searchMatches.isEmpty() ? null : searchMatches.getFirst();
        }).bounds(bodyX + bodyW - 90, bodyY + 42, 90, 18).build());

        if (hasPickedCell) {
            DonutRegionService.RegionZone z = DonutRegionService.getZoneAtCell(pickedRow, pickedCol);
            this.addRenderableWidget(Button.builder(Component.literal("RTP " + z.displayName), btn ->
                    JordyClientMod.sendCommand(z.rtpCommand))
                    .bounds(bodyX + 206, bodyY + 136, bodyW - 206, 20).build());
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // Full-screen solid dark backdrop (completely covers world/background behind UI)
        graphics.fill(0, 0, this.width, this.height, 0xE605080F);

        // Main window container
        graphics.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xFF0C111D);
        graphics.outline(panelX, panelY, panelW, panelH, 0xFF3B4963);
        graphics.fill(panelX, panelY, panelX + panelW, panelY + 3, 0xFF38BDF8);

        // Left sidebar container
        graphics.fill(panelX + 1, panelY + 3, panelX + navW, panelY + panelH - 1, 0xFF12192B);
        graphics.verticalLine(panelX + navW, panelY + 3, panelY + panelH - 1, 0xFF273449);

        // Profile summary in sidebar
        String playerName = (this.minecraft != null && this.minecraft.player != null)
                ? this.minecraft.player.getName().getString() : "Player";
        PlayerSkin skin = getPlayerSkin();
        if (skin != null) {
            PlayerFaceExtractor.extractRenderState(graphics, skin, panelX + 48, panelY + 14, 14);
        }
        graphics.text(this.font, Component.literal("JORDYCLIENT"), panelX + 48, panelY + 32, 0xFF38BDF8, true);
        graphics.text(this.font, Component.literal(playerName), panelX + 48, panelY + 44, 0xFFFFFFFF, true);

        String balStr = BalanceManager.hasBalance()
                ? MoneyParser.formatShort(BalanceManager.getCurrentBalance())
                : "Run /bal";
        graphics.text(this.font, Component.literal("Bal: " + balStr), panelX + 12, panelY + 70, 0xFF34D399, true);
        graphics.text(this.font, Component.literal("Menu Key: RShift"), panelX + 12, panelY + 84, 0xFF94A3B8, false);
        graphics.horizontalLine(panelX + 8, panelX + navW - 8, panelY + 104, 0xFF273449);

        // Active page title bar
        graphics.text(this.font, Component.literal("JORDYCLIENT  ▸  " + activeTab.title.toUpperCase(Locale.ROOT)),
                bodyX, bodyY, 0xFFFFFFFF, true);
        graphics.horizontalLine(bodyX, bodyX + bodyW, bodyY + 12, 0xFF273449);

        // Draw page labels & custom visuals first, then widgets on top so nothing is covered
        switch (activeTab) {
            case MESSAGES -> drawMessagesLabels(graphics);
            case BALANCE -> drawBalanceCard(graphics);
            case RTP -> drawRtpLabels(graphics);
            case TEXT -> drawTextList(graphics);
            case AUCTIONS -> drawAuctionsLabels(graphics);
            case TEXTURE_PACKS -> drawTexturePacksList(graphics);
            case LOOTDROP_FINDER -> drawInteractiveRegionMap(graphics, mouseX, mouseY);
        }

        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void drawMessagesLabels(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.literal("Send Direct Message (/msg):"), bodyX, bodyY + 21, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal("Message Content:"), bodyX, bodyY + 61, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal("Online Players (Click to autofill recipient):"), bodyX, bodyY + 111, 0xFF38BDF8, true);
    }

    private void drawBalanceCard(GuiGraphicsExtractor graphics) {
        String bal = BalanceManager.hasBalance()
                ? MoneyParser.formatShort(BalanceManager.getCurrentBalance())
                : "No balance cached yet";
        double delta = BalanceManager.getDailyDelta();
        int deltaCol = delta > 0 ? 0xFF34D399 : (delta < 0 ? 0xFFF87171 : 0xFFCBD5E1);

        graphics.fill(bodyX, bodyY + 24, bodyX + bodyW, bodyY + 122, 0xFF151E33);
        graphics.outline(bodyX, bodyY + 24, bodyW, 98, 0xFF2B3B55);

        graphics.text(this.font, Component.literal("Current Balance:"), bodyX + 12, bodyY + 34, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal(bal), bodyX + 12, bodyY + 48, 0xFFFFFFFF, true);

        graphics.text(this.font, Component.literal("Daily Change (" + JordyConfig.data.trackedDate + "):"), bodyX + 12, bodyY + 70, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal(MoneyParser.formatSignedShort(delta)), bodyX + 12, bodyY + 84, deltaCol, true);
        graphics.text(this.font, Component.literal("Source: " + BalanceManager.getSourceLabel()), bodyX + 12, bodyY + 104, 0xFF64748B, false);
    }

    private void drawRtpLabels(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.literal("Select Region & RTP:"), bodyX, bodyY + 21, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal("Random Teleport Queue:"), bodyX + 226, bodyY + 21, 0xFF94A3B8, false);
    }

    private void drawTextList(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.literal("Create & Drag HUD Text Overlays:"), bodyX, bodyY + 19, 0xFF94A3B8, false);
        List<JordyConfig.HudTextEntry> entries = JordyConfig.data.hudTexts;
        if (entries.isEmpty()) {
            graphics.text(this.font, Component.literal("No HUD text overlays yet."), bodyX, bodyY + 80, 0xFF64748B, false);
        }
        for (int i = 0; i < Math.min(7, entries.size()); i++) {
            JordyConfig.HudTextEntry e = entries.get(i);
            graphics.text(this.font, Component.literal(String.format("%s (%.1fx) @ %d,%d", e.text, e.scale, e.x, e.y)),
                    bodyX, bodyY + 81 + i * 24, e.color | 0xFF000000, true);
        }
    }

    private void drawAuctionsLabels(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.literal("Auction Item:"), bodyX, bodyY + 19, 0xFF94A3B8, false);
        graphics.fill(bodyX + bodyW - 34, bodyY + 28, bodyX + bodyW - 8, bodyY + 54, 0xFF1B263B);
        graphics.outline(bodyX + bodyW - 34, bodyY + 28, 26, 26, 0xFF475569);
        graphics.item(currentAuctionStack, bodyX + bodyW - 29, bodyY + 33);

        graphics.text(this.font, Component.literal("Min Bid:"), bodyX, bodyY + 61, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal("Est. Worth:"), bodyX + 122, bodyY + 61, 0xFF94A3B8, false);
        graphics.text(this.font, Component.literal("Timer (s):"), bodyX + 244, bodyY + 61, 0xFF94A3B8, false);

        graphics.text(this.font, Component.literal("Incoming Payments:"), bodyX, bodyY + 138, 0xFF34D399, true);
        List<AuctionManager.PaymentEvent> payments = AuctionManager.getRecentPayments();
        if (payments.isEmpty()) {
            graphics.text(this.font, Component.literal("Listening for '<user> paid you <amount>'..."), bodyX, bodyY + 154, 0xFF64748B, false);
        } else {
            for (int i = 0; i < Math.min(7, payments.size()); i++) {
                AuctionManager.PaymentEvent pe = payments.get(i);
                graphics.text(this.font, Component.literal("• " + pe.payer() + " paid you " + MoneyParser.formatShort(pe.amount())),
                        bodyX, bodyY + 154 + i * 14, 0xFFE2E8F0, false);
            }
        }
    }

    private void drawTexturePacksList(GuiGraphicsExtractor graphics) {
        if (this.minecraft == null) return;
        graphics.text(this.font, Component.literal("Installed Resource Packs:"), bodyX, bodyY + 19, 0xFF94A3B8, false);
        PackRepository repo = this.minecraft.getResourcePackRepository();
        List<Pack> packs = new ArrayList<>(repo.getAvailablePacks());
        int visibleCount = 8;
        for (int i = 0; i < visibleCount && (packPage * visibleCount + i) < packs.size(); i++) {
            Pack pack = packs.get(packPage * visibleCount + i);
            String title = pack.getTitle().getString();
            if (title.length() > 40) title = title.substring(0, 39) + "...";
            graphics.text(this.font, Component.literal(title), bodyX, bodyY + 37 + i * 26, 0xFFFFFFFF, true);
        }
    }

    private void drawInteractiveRegionMap(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int cellPx = 21;
        this.gridSize = cellPx * 9; // 189x189
        this.gridX = bodyX;
        this.gridY = bodyY + 66;

        // Draw biome cells if enabled
        for (int r = 0; r < 9; r++) {
            for (int c = 0; c < 9; c++) {
                int cx = gridX + c * cellPx;
                int cy = gridY + r * cellPx;
                int wx = -225_000 + c * 50_000 + 25_000;
                int wz = -225_000 + r * 50_000 + 25_000;
                int col = drawBiomeCells ? DonutRegionService.sampleBiomeColor(parsedSeed, wx, wz) : 0xFF172033;
                graphics.fill(cx, cy, cx + cellPx, cy + cellPx, col);
            }
        }

        // Draw uploaded DonutSMP Regions image if enabled
        if (drawRegionsPhoto) {
            try {
                graphics.blit(
                        RenderPipelines.GUI_TEXTURED,
                        REGIONS_IMAGE,
                        gridX, gridY,
                        0.0f, 0.0f,
                        gridSize, gridSize,
                        gridSize, gridSize
                );
            } catch (Exception ignored) {}
        }

        // Interactive 9x9 grid hover + selection
        int hoverR = -1, hoverC = -1;
        for (int r = 0; r < 9; r++) {
            for (int c = 0; c < 9; c++) {
                int cx = gridX + c * cellPx;
                int cy = gridY + r * cellPx;
                boolean hovered = mouseX >= cx && mouseX < cx + cellPx && mouseY >= cy && mouseY < cy + cellPx;
                boolean selected = hasPickedCell && r == pickedRow && c == pickedCol;
                if (hovered) { hoverR = r; hoverC = c; }

                int outline = selected ? 0xFFFFFFFF : (hovered ? 0xFFFACC15 : 0x660F172A);
                graphics.outline(cx, cy, cellPx, cellPx, outline);
            }
        }

        // Search coordinate pins
        for (DonutRegionService.LootSearchResult res : searchMatches) {
            int px = gridX + (int) (((res.x() + 225_000.0) / 450_000.0) * gridSize);
            int py = gridY + (int) (((res.z() + 225_000.0) / 450_000.0) * gridSize);
            int pin = (res == topMatch) ? 0xFFFF2244 : 0xFFFACC15;
            graphics.fill(px - 3, py - 3, px + 3, py + 3, pin);
            graphics.outline(px - 4, py - 4, 8, 8, 0xFF000000);
        }

        // Side inspector panel
        int sideInfoX = gridX + gridSize + 12;
        int sideInfoY = gridY;
        int inspR = hoverR >= 0 ? hoverR : (hasPickedCell ? pickedRow : -1);
        int inspC = hoverC >= 0 ? hoverC : (hasPickedCell ? pickedCol : -1);

        graphics.fill(sideInfoX, sideInfoY, bodyX + bodyW, sideInfoY + 64, 0xFF151E33);
        graphics.outline(sideInfoX, sideInfoY, bodyX + bodyW - sideInfoX, 64, 0xFF2B3B55);

        if (inspR >= 0 && inspC >= 0) {
            int num = DonutRegionService.getCellNumber(inspR, inspC);
            DonutRegionService.RegionZone z = DonutRegionService.getZoneAtCell(inspR, inspC);
            int minX = -225_000 + inspC * 50_000;
            int minZ = -225_000 + inspR * 50_000;
            graphics.text(this.font, Component.literal("Zone #" + num + " • " + z.displayName), sideInfoX + 6, sideInfoY + 5, 0xFF38BDF8, true);
            graphics.text(this.font, Component.literal("X: " + minX + " to " + (minX + 50_000)), sideInfoX + 6, sideInfoY + 18, 0xFFE2E8F0, false);
            graphics.text(this.font, Component.literal("Z: " + minZ + " to " + (minZ + 50_000)), sideInfoX + 6, sideInfoY + 30, 0xFFE2E8F0, false);
            graphics.text(this.font, Component.literal("Click cell to lock & RTP"), sideInfoX + 6, sideInfoY + 44, 0xFF34D399, false);
        } else {
            graphics.text(this.font, Component.literal("Interactive DonutSMP Map"), sideInfoX + 6, sideInfoY + 6, 0xFF38BDF8, true);
            graphics.text(this.font, Component.literal("Hover or click any square"), sideInfoX + 6, sideInfoY + 20, 0xFFCBD5E1, false);
            graphics.text(this.font, Component.literal("to inspect coordinates &"), sideInfoX + 6, sideInfoY + 32, 0xFFCBD5E1, false);
            graphics.text(this.font, Component.literal("teleport to that region."), sideInfoX + 6, sideInfoY + 44, 0xFF34D399, false);
        }

        int listY = sideInfoY + 96;
        graphics.text(this.font, Component.literal("Seed Matches:"), sideInfoX, listY, 0xFFFACC15, true);
        if (searchMatches.isEmpty()) {
            graphics.text(this.font, Component.literal("No matches searched yet."), sideInfoX, listY + 14, 0xFF64748B, false);
        } else {
            for (int i = 0; i < Math.min(4, searchMatches.size()); i++) {
                DonutRegionService.LootSearchResult r = searchMatches.get(i);
                graphics.text(this.font, Component.literal(String.format("#%d %d, %d (%d%%)", r.cellNumber(), r.x(), r.z(), r.confidencePercent())),
                        sideInfoX, listY + 14 + i * 16, 0xFFFFFFFF, false);
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x();
        double my = event.y();

        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (activeTab == Tab.LOOTDROP_FINDER && gridSize > 0
                    && mx >= gridX && mx < gridX + gridSize && my >= gridY && my < gridY + gridSize) {
                int cellPx = gridSize / 9;
                int c = Math.min(8, Math.max(0, (int) ((mx - gridX) / cellPx)));
                int r = Math.min(8, Math.max(0, (int) ((my - gridY) / cellPx)));
                pickedRow = r;
                pickedCol = c;
                hasPickedCell = true;
                DonutRegionService.RegionZone z = DonutRegionService.getZoneAtCell(r, c);
                for (int i = 0; i < RTP_COMMANDS.length; i++) {
                    if (z.rtpCommand.endsWith(RTP_COMMANDS[i])) {
                        selectedRtpIndex = i;
                        break;
                    }
                }
                rebuildWidgets();
                return true;
            }

            for (JordyConfig.HudTextEntry entry : JordyConfig.data.hudTexts) {
                if (!entry.visible) continue;
                int w = (int) (this.font.width(entry.text) * entry.scale) + 8;
                int h = (int) (10 * entry.scale) + 6;
                if (mx >= entry.x - 4 && mx <= entry.x + w && my >= entry.y - 4 && my <= entry.y + h) {
                    draggedOverlayId = entry.id;
                    dragDx = (int) mx - entry.x;
                    dragDy = (int) my - entry.y;
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggedOverlayId != null) {
            for (JordyConfig.HudTextEntry entry : JordyConfig.data.hudTexts) {
                if (entry.id.equals(draggedOverlayId)) {
                    entry.x = (int) event.x() - dragDx;
                    entry.y = (int) event.y() - dragDy;
                    return true;
                }
            }
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggedOverlayId != null) {
            draggedOverlayId = null;
            JordyConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
