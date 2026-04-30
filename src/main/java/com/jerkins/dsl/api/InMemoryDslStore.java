package com.jerkins.dsl.api;

import java.util.LinkedHashMap;
import java.util.Map;

public final class InMemoryDslStore implements DslStore {
    private final Map<String, DslRecord> records = new LinkedHashMap<String, DslRecord>();

    public DslRecord find(String id) {
        return records.get(id);
    }

    public void save(DslRecord record) {
        records.put(record.getId(), record);
    }
}
