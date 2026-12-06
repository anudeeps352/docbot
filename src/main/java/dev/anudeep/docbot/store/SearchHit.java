package dev.anudeep.docbot.store;

/** A search result, shaped like the {@code search_docs} tool contract. */
public record SearchHit(long id, String title, String docType, String summary) {}
