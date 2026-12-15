package com.aurora.studio.plus.model;

import java.util.Locale;

/**
 * 浏览排序方式。
 */
public enum SortMode {

    NEWEST("最新上架", "listed_at DESC"),
    PRICE_ASC("价格从低到高", "price ASC"),
    PRICE_DESC("价格从高到低", "price DESC");

    private final String displayName;
    private final String orderBy;

    SortMode(String displayName, String orderBy) {
        this.displayName = displayName;
        this.orderBy = orderBy;
    }

    public String displayName() {
        return displayName;
    }

    public String orderBy() {
        return orderBy;
    }

    public SortMode next() {
        SortMode[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    public static SortMode byName(String name) {
        if (name == null || name.isEmpty()) {
            return NEWEST;
        }
        try {
            return valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return NEWEST;
        }
    }
}
