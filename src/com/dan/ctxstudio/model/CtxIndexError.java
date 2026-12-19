package com.dan.ctxstudio.model;

import java.sql.Timestamp;

/** Eintrag aus CTX_USER_INDEX_ERRORS. */
public class CtxIndexError {
    public String index;
    public Timestamp timestamp;
    public String textKey;
    public String text;
}
