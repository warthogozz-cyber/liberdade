package br.com.liberdadefamilia.markets;

/** Read-only summary of the family's personal basket inflation over a rolling window (percentage only). */
public record PersonalInflationSnapshot(String percent, String windowLabel, int sampleSize) {}
