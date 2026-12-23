package dev.bebrik.donutauction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.regex.*;

/** Логика аукциона без классов Minecraft. */
public class Auction {
    public String itemId, itemName;
    public BigDecimal min;
    public long endsAt;
    public String leader;
    public LinkedHashMap<String, BigDecimal> totals = new LinkedHashMap<>();
    /** Заплатили после конца: не считается, но деньги надо вернуть. */
    public LinkedHashMap<String, BigDecimal> late = new LinkedHashMap<>();

    // Строка целиком: обычное сообщение игрока "Vasya: X paid you $5" не пройдёт.
    private static final Pattern PAY = Pattern.compile(
        "^\\s*(\\.?[A-Za-z0-9_]{1,16}) paid you \\$\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([KMBT]?)\\.?\\s*$",
        Pattern.CASE_INSENSITIVE);

    public record Payment(String name, BigDecimal amount) {}

    public static Payment parse(String line) {
        Matcher m = PAY.matcher(line.replaceAll("§.", ""));
        if (!m.matches()) return null;
        return new Payment(m.group(1), amount(m.group(2) + m.group(3)));
    }

    /** "1500", "1,500", "2.5m" -> число; null, если не число или не больше нуля. */
    public static BigDecimal amount(String s) {
        s = s.trim().replace(",", "").replace("$", "").toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return null;
        int power = "kmbt".indexOf(s.charAt(s.length() - 1)) + 1;
        if (power > 0) s = s.substring(0, s.length() - 1);
        if (!s.matches("[0-9]{1,15}(\\.[0-9]+)?")) return null;
        BigDecimal v = new BigDecimal(s).multiply(BigDecimal.TEN.pow(3 * power));
        return v.signum() > 0 ? v : null;
    }

    public static String money(BigDecimal v) {
        String[] suf = {"", "K", "M", "B", "T"};
        int i = 0;
        BigDecimal k = BigDecimal.valueOf(1000);
        while (v.compareTo(k) >= 0 && i < 4) { v = v.divide(k); i++; }
        return "$" + v.setScale(2, RoundingMode.DOWN).stripTrailingZeros().toPlainString() + suf[i];
    }

    public boolean running(long now) { return now < endsAt; }

    /** Платёж меньше минимума не считается. Лидер меняется только если его сумма СТРОГО больше. */
    public void pay(Payment p, long now) {
        if (p.amount() == null) return;
        if (!running(now)) { late.merge(p.name(), p.amount(), BigDecimal::add); return; }
        if (p.amount().compareTo(min) < 0) return;
        BigDecimal sum = totals.merge(p.name(), p.amount(), BigDecimal::add);
        if (leader == null || sum.compareTo(totals.get(leader)) > 0) leader = p.name();
    }
}
