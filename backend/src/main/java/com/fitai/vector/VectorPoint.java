package com.fitai.vector;

import java.util.List;
import java.util.Map;

public record VectorPoint(String id, List<Float> vector, Map<String, Object> payload) {
}
