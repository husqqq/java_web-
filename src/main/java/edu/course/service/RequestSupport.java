package edu.course.service;

import java.util.LinkedHashMap;
import java.util.Map;

public final class RequestSupport {
    public static void require(boolean ok, String message) { if (!ok) throw new RequestProblem(400, message); }
    public static Map<String,Object> map(Object... values) {
        Map<String,Object> result = new LinkedHashMap<>();
        for (int i=0; i<values.length; i+=2) result.put((String)values[i],values[i+1]);
        return result;
    }
}
