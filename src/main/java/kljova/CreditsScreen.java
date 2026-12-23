package kljova;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class CreditsScreen extends Screen {
    private static final String[] LINES = {"CHECKMATE!", "", "The Ender Dragon was defeated", "on the chessboard", "", "",
        "GAME", "Kljova", "", "IDEA", "Kljova", "", "EDITING", "Kljova", "", "OPPONENT", "Ender Dragon (1200 ELO)", "", "",
        "Thanks for watching!", "", "YouTube: KLJOVA", "Subscribe for more!"};
    private int ticks;
    public CreditsScreen() { super(Component.literal("Kljova")); }
    @Override public void tick() { ticks++; }
    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xFF0B0014);
        float y = height - (ticks + delta) * 0.9f;
        for (int i = 0; i < LINES.length; i++) {
            float ly = Math.max(y + i * 24, i == LINES.length - 2 ? height / 2f : -100);
            if (i == LINES.length - 1) ly = Math.max(y + i * 24, height / 2f + 24);
            g.pose().pushPose();
            g.pose().translate(width / 2f, ly, 0);
            g.pose().scale(1.5f, 1.5f, 1);
            g.drawCenteredString(font, LINES[i], 0, 0, LINES[i].contains("KLJOVA") || LINES[i].equals("CHECKMATE!") ? 0xFFFFD700 : 0xFFFFFFFF);
            g.pose().popPose();
        }
        g.drawString(font, "Press ESC to continue", 6, height - 12, 0xFF777777);
    }
}
