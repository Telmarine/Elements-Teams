package com.tac5studios.elementsteams.transfer;

import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * A forgiving SNBT reader for other mods' save files. Entries may be split by commas or new lines
 * (some mods write one entry per line with no commas), keys may be quoted or bare.
 */
final class Snbt {

    private final String s;
    private int i;

    private Snbt(String s) {
        this.s = s;
    }

    static CompoundTag parse(String text) {
        Snbt p = new Snbt(text);
        p.skip();
        Tag t = p.value();
        if (!(t instanceof CompoundTag c)) throw new IllegalArgumentException("not a compound");
        return c;
    }

    private void skip() {
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c) || c == ',') i++;
            else if (c == '/' && i + 1 < s.length() && s.charAt(i + 1) == '/') {
                while (i < s.length() && s.charAt(i) != '\n') i++;
            } else break;
        }
    }

    private char peek() {
        if (i >= s.length()) throw new IllegalArgumentException("unexpected end");
        return s.charAt(i);
    }

    private Tag value() {
        char c = peek();
        if (c == '{') return compound();
        if (c == '[') return list();
        if (c == '"' || c == '\'') return StringTag.valueOf(quoted());
        return scalar(bare());
    }

    private CompoundTag compound() {
        i++;
        CompoundTag t = new CompoundTag();
        while (true) {
            skip();
            if (peek() == '}') {
                i++;
                return t;
            }
            String key = peek() == '"' || peek() == '\'' ? quoted() : bare();
            skip();
            if (peek() != ':') throw new IllegalArgumentException("expected : after " + key);
            i++;
            skip();
            t.put(key, value());
        }
    }

    private Tag list() {
        i++;
        skip();
        String type = null;
        if (i + 1 < s.length() && s.charAt(i + 1) == ';' && "BIL".indexOf(s.charAt(i)) >= 0) {
            type = String.valueOf(s.charAt(i));
            i += 2;
        }
        List<Tag> items = new ArrayList<>();
        while (true) {
            skip();
            if (peek() == ']') {
                i++;
                break;
            }
            items.add(value());
        }
        if ("I".equals(type)) {
            int[] a = new int[items.size()];
            for (int k = 0; k < a.length; k++) a[k] = items.get(k) instanceof net.minecraft.nbt.NumericTag n ? n.getAsInt() : 0;
            return new IntArrayTag(a);
        }
        ListTag out = new ListTag();
        for (Tag t : items) {
            try {
                out.add(t);
            } catch (UnsupportedOperationException mixed) {
                // mixed types in one list: keep what fits
            }
        }
        return out;
    }

    private String quoted() {
        char q = s.charAt(i++);
        StringBuilder b = new StringBuilder();
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '\\' && i < s.length()) b.append(s.charAt(i++));
            else if (c == q) return b.toString();
            else b.append(c);
        }
        throw new IllegalArgumentException("unclosed string");
    }

    private String bare() {
        int start = i;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c) || c == ',' || c == ':' || c == '}' || c == ']' || c == '{' || c == '[') break;
            i++;
        }
        if (start == i) throw new IllegalArgumentException("unexpected '" + s.charAt(i) + "'");
        return s.substring(start, i);
    }

    private static Tag scalar(String v) {
        if (v.equals("true")) return ByteTag.valueOf(true);
        if (v.equals("false")) return ByteTag.valueOf(false);
        try {
            char last = Character.toLowerCase(v.charAt(v.length() - 1));
            String n = v.substring(0, v.length() - 1);
            switch (last) {
                case 'b': return ByteTag.valueOf(Byte.parseByte(n));
                case 's': return ShortTag.valueOf(Short.parseShort(n));
                case 'l': return LongTag.valueOf(Long.parseLong(n));
                case 'f': return FloatTag.valueOf(Float.parseFloat(n));
                case 'd': return DoubleTag.valueOf(Double.parseDouble(n));
                default:
            }
            if (v.contains(".")) return DoubleTag.valueOf(Double.parseDouble(v));
            return IntTag.valueOf(Integer.parseInt(v));
        } catch (NumberFormatException notNumber) {
            return StringTag.valueOf(v);
        }
    }
}
