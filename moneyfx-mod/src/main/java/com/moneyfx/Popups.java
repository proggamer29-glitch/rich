package com.moneyfx;

import java.util.ArrayList;
import java.util.List;

/** Top-right cards with who paid and how much. They show right away and stack. */
public final class Popups {
    private static final float SECONDS = 6f;
    private static final int WIDTH = 136, HEIGHT = 26, MAX = 5;

    private record Popup(String name, double amount, long born) {}

    private final List<Popup> list = new ArrayList<>();

    public void add(String name, double amount, long now) {
        list.add(0, new Popup(name, amount, now));    // newest on top
        if (list.size() > MAX) list.remove(MAX);
    }

    public void draw(Canvas c, long now) {
        list.removeIf(p -> (now - p.born()) / 1e9f >= SECONDS);
        int y = 4;
        for (Popup p : list) {
            float t = (now - p.born()) / 1e9f;
            float in = Math.max(0, Math.min(1, Math.min(t / 0.3f, (SECONDS - t) / 0.3f)));
            float eased = 1 - (1 - in) * (1 - in);
            int x = c.width() - Math.round((WIDTH + 4) * eased);   // slides in from the right
            int color = Tier.of(p.amount()).color;
            c.rect(x, y, x + WIDTH, y + HEIGHT, 0xD0101018);
            c.rect(x, y, x + 3, y + HEIGHT, color);
            c.head(p.name(), x + 7, y + 4, 18);
            int textX = x + (28 + WIDTH) / 2;           // centered in the space right of the head
            c.text(p.name(), textX, y + 4, 1f, 0xFFFFFFFF);
            c.text("paid you " + Payments.format(p.amount()), textX, y + 15, 1f, color);
            y += HEIGHT + 3;
        }
    }
}
