package com.mariadroid.server;

/** SQL কোটিং। */
final class Sql {
    static String id(String name) { return "`" + name.replace("`", "``") + "`"; }
    static String str(String value) { return "'" + value.replace("\\", "\\\\").replace("'", "''") + "'"; }
}
