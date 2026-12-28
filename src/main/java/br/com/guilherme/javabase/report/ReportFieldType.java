package br.com.guilherme.javabase.report;

public enum ReportFieldType {
    TEXT, NUMBER, DATE, DATETIME, BOOLEAN, ENUM;

    public boolean isDate() {
        return this == DATE || this == DATETIME;
    }
}
