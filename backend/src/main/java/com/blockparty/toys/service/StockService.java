package com.blockparty.toys.service;

import com.blockparty.toys.model.StockLog;
import com.blockparty.toys.model.Toy;
import com.blockparty.toys.model.ToyColor;
import com.blockparty.toys.repository.StockLogRepository;

import org.springframework.stereotype.Service;

/** The only place that changes stock, so online orders, store sales and admin edits all share one inventory and one history. */
@Service
public class StockService {

    private final StockLogRepository logs;

    public StockService(StockLogRepository logs) {
        this.logs = logs;
    }

    public void change(Toy t, int delta, String reason, String ref, String who) {
        change(t, null, delta, reason, ref, who);
    }

    /** Colour-aware change. A toy with colours keeps one stock number per colour; "stock" is always their total.
     *  If the colour is unknown (for example a counter sale), stock is taken from the colours in order, and added back to the first colour. */
    public void change(Toy t, String color, int delta, String reason, String ref, String who) {
        if (t.colors == null || t.colors.isEmpty()) {
            t.stock += delta;
        } else {
            ToyColor c = t.colorNamed(color);
            if (c != null) c.stock += delta;
            else if (delta > 0) t.colors.get(0).stock += delta;
            else {
                int need = -delta;
                for (ToyColor x : t.colors) { int take = Math.min(Math.max(0, x.stock), need); x.stock -= take; need -= take; }
            }
            t.stock = t.colors.stream().mapToInt(x -> x.stock).sum();
        }
        log(t, delta, reason, ref, who, color);
    }

    public void set(Toy t, int newStock, String reason, String ref, String who) {
        int delta = newStock - t.stock;
        if (t.colors != null && !t.colors.isEmpty()) { change(t, null, delta, reason, ref, who); return; }
        t.stock = newStock;
        log(t, delta, reason, ref, who);
    }

    public void log(Toy t, int delta, String reason, String ref, String who) {
        log(t, delta, reason, ref, who, null);
    }

    public void log(Toy t, int delta, String reason, String ref, String who, String color) {
        if (delta == 0) return;
        StockLog l = new StockLog();
        l.toyId = t.id;
        l.toyName = color == null || color.isBlank() ? t.name : t.name + " (" + color + ")";
        l.delta = delta;
        l.stockAfter = t.stock;
        l.reason = reason;
        l.ref = ref;
        l.byWho = who;
        logs.save(l);
    }
}
