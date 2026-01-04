package com.crawlerkolkkz.parser;

import com.crawlerkolkkz.model.CarData;

import java.util.ArrayList;
import java.util.List;

public class CarValidator {

    public List<String> validate(CarData d, com.crawlerkolkkz.InMemoryStore.Item item) {
        List<String> issues = new ArrayList<>();

        if (d == null) {
            issues.add("NO_DATA");
            return issues;
        }

        if (d.title == null || d.title.trim().isEmpty()) issues.add("MISSING_TITLE");
        if (d.year == null || d.year <= 0) issues.add("MISSING_YEAR");
        if (d.mileageKm == null || d.mileageKm <= 0) issues.add("MISSING_MILEAGE");

        // 排量：优先用抓取结果，否则看 manual 是否已经填了
        boolean hasEngine =
                (d.displacementCm3 != null && d.displacementCm3 > 0)
                        || (item.manual != null && item.manual.get("engine_cc") != null && !item.manual.get("engine_cc").trim().isEmpty());

        if (!hasEngine) issues.add("MISSING_ENGINE_CC");

        return issues;
    }
}

