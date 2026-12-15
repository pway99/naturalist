package com.naturalist.zone;

import com.naturalist.ddd.EntityName;

public final class ZoneId extends EntityName {

    private ZoneId(String value) {
        super(value);
    }

    public static ZoneId of(String value) {
        return new ZoneId(value);
    }

    @Override
    protected int maxLength() {
        return 64;
    }
}