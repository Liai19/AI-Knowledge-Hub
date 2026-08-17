package com.fitai.vector;

import java.util.Map;

public record QdrantHit(String id, double score, Map<String, Object> payload) {
}
