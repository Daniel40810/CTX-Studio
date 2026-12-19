package com.dan.ctxstudio.model;

/** Eintrag aus CTX_PREFERENCES (eigene + CTXSYS-Defaults). */
public class CtxPreference {

    public String owner;
    public String name;
    public String prefClass;   // DATASTORE, LEXER, WORDLIST, STORAGE, FILTER, SECTION_GROUP, STOPLIST …
    public String object;      // z. B. BASIC_LEXER, DIRECT_DATASTORE

    public String qualified() {
        return owner == null || owner.isEmpty() ? name : owner + "." + name;
    }

    @Override
    public String toString() { return qualified(); }
}
