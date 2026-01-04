package com.crawlerkolkkz.tools;


import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Regexes {

    /* ========== 年份 ========== */

    // 对齐 Python: parse_year_from_text
    public static Integer parseYear(String text, String model) {
        if (model != null) {
            Matcher m1 = Pattern.compile("(\\d{4})款").matcher(model);
            if (m1.find()) return Integer.parseInt(m1.group(1));
        }

        if (text != null) {
            Matcher m2 = Pattern.compile("(\\d{4})年上牌").matcher(text);
            if (m2.find()) return Integer.parseInt(m2.group(1));

            Matcher m3 = Pattern.compile("(20\\d{2})").matcher(text);
            if (m3.find()) return Integer.parseInt(m3.group(1));
        }
        return null;
    }

    /* ========== 里程 ========== */

    // 对齐 Python: parse_mileage_km
    public static Integer parseMileageKm(String text) {
        if (text == null) return null;

        Matcher m1 = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*万公里").matcher(text);
        if (m1.find()) {
            double v = Double.parseDouble(m1.group(1));
            return (int) (v * 10000);
        }

        Matcher m2 = Pattern.compile("(\\d+)\\s*公里").matcher(text);
        if (m2.find()) {
            return Integer.parseInt(m2.group(1));
        }
        return null;
    }

    /* ========== 价格（CNY） ========== */

    // 对齐 Python: parse_price_cny
    public static Long parsePriceCny(String text) {
        if (text == null) return null;

        Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*万").matcher(text);
        if (m.find()) {
            double v = Double.parseDouble(m.group(1));
            return (long) (v * 10000);
        }
        return null;
    }

    // 对齐 Python: parse_price_cny_from_html
    public static Long parsePriceCnyFromHtml(String html) {
        if (html == null) return null;

        Matcher m = Pattern
                .compile("real-price__value\">(\\d+(?:\\.\\d+)?)<")
                .matcher(html);
        if (m.find()) {
            double v = Double.parseDouble(m.group(1));
            return (long) (v * 10000);
        }
        return null;
    }

    /* ========== 排量 ========== */

    // 对齐 Python: guess_displacement
    public static String guessDisplacement(String text) {
        if (text == null) return null;

        Matcher m1 = Pattern.compile("(\\d\\.\\d)T").matcher(text);
        if (m1.find()) return m1.group(0);

        Matcher m2 = Pattern.compile("(\\d\\.\\d)L").matcher(text);
        if (m2.find()) return m2.group(0);

        return null;
    }

    // 对齐 Python: normalize_engine_displacement_cm3
    public static Integer normalizeEngineDisplacementCm3(String raw) {
        if (raw == null) return null;

        String s = raw.trim().toLowerCase();

        // 1500cc / 1998 cc
        if (s.contains("cc")) {
            Matcher m = Pattern.compile("(\\d{3,4})").matcher(s);
            if (m.find()) return Integer.parseInt(m.group(1));
            return null;
        }

        // 2.0L / 1.5T / 2.0
        Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?)").matcher(s);
        if (!m.find()) return null;

        double liters = Double.parseDouble(m.group(1));
        return (int) Math.round(liters * 1000);
    }

    // 1) parse_title_brand_model
    public static String[] parseTitleBrandModel(String title) {
        if (title == null) return new String[]{"", ""};
        String t = title.replace("二手车", "").trim();
        int idx = t.indexOf("价格");
        if (idx >= 0) t = t.substring(0, idx).trim();

        String[] parts = t.split("\\s+");
        if (parts.length >= 2) {
            String brand = parts[0];
            StringBuilder model = new StringBuilder();
            for (int i = 1; i < parts.length; i++) {
                if (i > 1) model.append(" ");
                model.append(parts[i]);
            }
            return new String[]{brand, model.toString()};
        }
        return new String[]{t, t};
    }

    // 2) parse_city（用 driver + regex）
    public static String parseCity(org.openqa.selenium.WebDriver driver, String fullText) {
        // selector1: span.city
        try {
            org.openqa.selenium.WebElement el = driver.findElement(org.openqa.selenium.By.cssSelector("span.city"));
            if (el != null && el.getText() != null && !el.getText().trim().isEmpty()) return el.getText().trim();
        } catch (Exception ignore) {}

        // selector2: .vehicle-summary__title span
        try {
            org.openqa.selenium.WebElement el = driver.findElement(org.openqa.selenium.By.cssSelector(".vehicle-summary__title span"));
            if (el != null && el.getText() != null && !el.getText().trim().isEmpty()) return el.getText().trim();
        } catch (Exception ignore) {}

        if (fullText == null) return "";

        // regex: /xx车源
        Matcher m1 = Pattern.compile("/([\\u4e00-\\u9fa5]+?)车源").matcher(fullText);
        if (m1.find()) return m1.group(1);

        // regex: xx二手车
        Matcher m2 = Pattern.compile("([\\u4e00-\\u9fa5]+)二手车").matcher(fullText);
        if (m2.find()) return m2.group(1);

        return "";
    }

    // 3) guess_source_country
    public static String guessSourceCountry(String text) {
        if (text == null) return "china";
        if (text.contains("韩国")) return "korea";
        if (text.contains("格鲁吉亚") || text.contains("乔治亚")) return "georgia";
        return "china";
    }

    // 4) guess_fuel_type
    public static String guessFuelType(String text) {
        if (text == null) return null;
        if (text.contains("汽油")) return "汽油";
        if (text.contains("柴油")) return "柴油";
        if (text.contains("纯电") || text.contains("纯电动") || text.contains("电动车")) return "纯电动";
        if (text.contains("混合动力") || text.contains("插电混动") || text.contains("油电混合")) return "混合动力";
        if (text.contains("增程")) return "增程式混合动力";
        return null;
    }

    // 5) guess_gearbox
    public static String guessGearbox(String text) {
        if (text == null) return null;
        if (text.contains("自动")) return "自动";
        if (text.contains("手动")) return "手动";
        if (text.contains("双离合")) return "双离合";
        return null;
    }

    // 6) guess_color
    public static String guessColor(String text) {
        if (text == null) return null;
        String[] colors = {"黑色","白色","灰色","银色","红色","蓝色","绿色","棕色","黄色","金色"};
        for (String c : colors) {
            if (text.contains(c)) return c;
        }
        return null;
    }

    // 7) parse_images
    public static class Images {
        public String main;
        public java.util.List<String> others;
        public Images(String main, java.util.List<String> others) { this.main = main; this.others = others; }
    }

    public static Images parseImages(org.openqa.selenium.WebDriver driver) {
        java.util.List<String> urls = new java.util.ArrayList<>();
        java.util.List<org.openqa.selenium.WebElement> imgs;

        try {
            org.openqa.selenium.WebElement container = driver.findElement(org.openqa.selenium.By.cssSelector("div.car-image-main-swiper"));
            imgs = container.findElements(org.openqa.selenium.By.cssSelector("img"));
        } catch (Exception e) {
            imgs = driver.findElements(org.openqa.selenium.By.tagName("img"));
        }

        for (org.openqa.selenium.WebElement img : imgs) {
            String src = img.getAttribute("src");
            if (src == null || src.isEmpty()) src = img.getAttribute("data-src");
            if (src == null || src.isEmpty()) continue;
            if (!src.contains("guazi")) continue;

            if (src.startsWith("//")) src = "https:" + src;
            int q = src.indexOf("?");
            if (q >= 0) src = src.substring(0, q);

            String lower = src.toLowerCase();
            if (!(lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp"))) {
                continue;
            }
            if (!urls.contains(src)) urls.add(src);
        }

        if (urls.isEmpty()) return new Images(null, java.util.Collections.emptyList());
        String main = urls.get(0);
        java.util.List<String> others = urls.size() > 1 ? urls.subList(1, urls.size()) : java.util.Collections.emptyList();
        return new Images(main, new java.util.ArrayList<>(others));
    }

    // 8) parse_inspection_summary（简化版：先把关键字段解析出来）
// 返回 Map<String,Object>，对齐你 Python 的 dict
    public static java.util.Map<String, Object> parseInspectionSummary(String fullText) {
        if (fullText == null) return null;

        // 去标签 + 统一分隔符 + 压缩空白
        String text = fullText.replaceAll("<[^>]+>", " ");
        text = text.replace("｜", " ").replace("丨", " ").replace("/", " ").replace("|", " ");
        text = text.replaceAll("\\s+", " ").trim();

        Integer percent = null;
        Matcher mPercent = Pattern.compile("成色\\s*(\\d{1,3})").matcher(text);
        if (mPercent.find()) percent = Integer.parseInt(mPercent.group(1));

        String grade = null;
        Matcher mGrade = Pattern.compile("车况\\s*([SABCD])").matcher(text);
        if (mGrade.find()) grade = mGrade.group(1);

        Integer mileageKm = null;
        Matcher mMileage = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(万)?\\s*公里").matcher(text);
        if (mMileage.find()) {
            double v = Double.parseDouble(mMileage.group(1));
            boolean isWan = "万".equals(mMileage.group(2));
            mileageKm = isWan ? (int)(v * 10000) : (int)v;
        }

        Integer ageMonths = null;
        Matcher mAgeYm = Pattern.compile("(\\d+)\\s*年\\s*(\\d+)\\s*个?月").matcher(text);
        if (mAgeYm.find()) {
            ageMonths = Integer.parseInt(mAgeYm.group(1)) * 12 + Integer.parseInt(mAgeYm.group(2));
        } else {
            Matcher mAgeY = Pattern.compile("(\\d+)\\s*年(?!内)").matcher(text);
            if (mAgeY.find()) ageMonths = Integer.parseInt(mAgeY.group(1)) * 12;
            else {
                Matcher mAgeIn = Pattern.compile("(\\d+)\\s*年内").matcher(text);
                if (mAgeIn.find()) ageMonths = Integer.parseInt(mAgeIn.group(1)) * 12;
            }
        }

        Integer claims = null;
        Matcher mClaims = Pattern.compile("理赔\\s*(\\d+)\\s*次").matcher(text);
        if (mClaims.find()) claims = Integer.parseInt(mClaims.group(1));

        Integer transfers = null;
        Matcher mTransfers = Pattern.compile("过户\\s*(\\d+)\\s*次").matcher(text);
        if (mTransfers.find()) transfers = Integer.parseInt(mTransfers.group(1));

        boolean nonFlood = text.contains("非泡水");
        boolean nonFire = text.contains("非火烧");
        boolean nonMajorAcc = text.contains("非重大事故");

        // 关键字段都没解析到 -> 返回 null
        if (percent == null && grade == null && claims == null && transfers == null) return null;

        // paint_condition 拼接
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (percent != null) parts.add("condition_" + percent + "%");
        if (grade != null) parts.add("grade_" + grade);
        if (nonFlood) parts.add("non_flood");
        if (nonFire) parts.add("non_fire");
        if (nonMajorAcc) parts.add("non_major_accident");
        String paintCondition = parts.isEmpty() ? "unknown" : String.join(" | ", parts);

        boolean hasAccidents = claims != null && claims > 0;
        String accidentDetails = hasAccidents
                ? ("claims=" + (claims == null ? "unknown" : claims) + ", transfers=" + (transfers == null ? "unknown" : transfers))
                : "";

        java.util.Map<String, Object> rec0 = new java.util.HashMap<>();
        rec0.put("claims_count", claims == null ? 0 : claims);
        rec0.put("transfer_count", transfers == null ? 0 : transfers);
        rec0.put("age_months", ageMonths);
        rec0.put("grade", grade);
        rec0.put("percent", percent);
        rec0.put("mileage_km", mileageKm);

        java.util.List<Object> insuranceRecords = new java.util.ArrayList<>();
        insuranceRecords.add(rec0);

        java.util.Map<String, Object> out = new java.util.HashMap<>();
        out.put("paint_condition", paintCondition);
        out.put("has_accidents", hasAccidents);
        out.put("accident_details", accidentDetails);
        out.put("insurance_records", insuranceRecords);

        // 这两个你 Python 是 today + "Guazi"
        out.put("inspection_date", java.time.LocalDate.now().toString());
        out.put("inspector_name", "Guazi");

        // overall_condition/performance_score 你 Python 有映射，这里先给个最接近：优先 grade，否则按 percent
        Integer overall = null;
        if (percent != null) overall = Math.max(1, Math.min(10, (percent + 9) / 10));
        out.put("overall_condition", overall);
        out.put("performance_score", overall);

        return out;
    }
}

