package com.jerkins.dsl.api;

public interface DslStore {
    DslRecord find(String id);

    void save(DslRecord record);
}
