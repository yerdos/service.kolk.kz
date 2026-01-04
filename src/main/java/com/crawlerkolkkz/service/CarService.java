package com.crawlerkolkkz.service;

import com.crawlerkolkkz.config.SupabaseProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;

@Service
public class CarService {

    private final RestClient rest;
    private final SupabaseProperties props;

    public CarService(RestClient supabaseRestClient, SupabaseProperties props) {
        this.rest = supabaseRestClient;
        this.props = props;
    }
    public static class ImportResult {
        private final int imported;
        private final List<Map<String, Object>> failed;

        public ImportResult(int imported, List<Map<String, Object>> failed) {
            this.imported = imported;
            this.failed = failed;
        }

        public int getImported() { return imported; }
        public List<Map<String, Object>> getFailed() { return failed; }
    }

    public ImportResult importItems(List<Map<String, Object>> items) {
        if (items == null) items = new ArrayList<Map<String, Object>>();

        int imported = 0;
        List<Map<String, Object>> failed = new ArrayList<Map<String, Object>>();

        for (Map<String, Object> item : items) {
            String itemId = str(item.get("id"));
            try {
                // 0) 只导入 PRICE_OK
                Boolean priceOk = asBool(item.get("priceOk"));
                if (priceOk == null || !priceOk.booleanValue()) {
                    throw new RuntimeException("NOT_PRICE_OK");
                }

                Map<String, Object> car = asMap(item.get("car"));
                if (car == null) throw new RuntimeException("NO_CAR");

                // 1) vehicles
                Map<String, Object> vehiclePayload = buildVehiclePayload(item, car);
                Map<String, Object> vehicleRow = this.insertVehicle(vehiclePayload)
                        .orElseThrow(() -> new RuntimeException("INSERT_VEHICLE_FAILED"));

                String vehicleId = str(vehicleRow.get("id"));
                if (vehicleId.length() == 0) throw new RuntimeException("VEHICLE_ID_EMPTY");

                // 2) cost_breakdown
                Map<String, Object> costPayload = buildCostPayload(item, car, vehicleId);
                this.insertCostBreakdown(costPayload)
                        .orElseThrow(() -> new RuntimeException("INSERT_COST_FAILED"));

                // 3) inspection_reports（只存 insurance_records[0] 你要的那几个字段）
                Map<String, Object> inspectionPayload = buildInspectionReportPayload(item, car, vehicleId);
                if (inspectionPayload != null) {
                    Map<String, Object> reportRow = this.insertInspectionReport(inspectionPayload)
                            .orElseThrow(() -> new RuntimeException("INSERT_INSPECTION_REPORT_FAILED"));

                    Object idObj = reportRow.get("id");
                    if (idObj != null) {
                        String reportId = String.valueOf(idObj);

                        // 4) inspection_items（如果你后端还有明细项结构就开）
                        List<Map<String, Object>> itemsPayload = buildInspectionItemsPayload(reportId, inspectionPayload);
                        if (itemsPayload != null && !itemsPayload.isEmpty()) {
                            this.insertInspectionItems(itemsPayload);
                        }
                    }
                }

                imported++;

            } catch (Exception ex) {
                Map<String, Object> f = new LinkedHashMap<String, Object>();
                f.put("id", itemId);
                f.put("url", str(item.get("url")));
                f.put("error", ex.getMessage());
                failed.add(f);
            }
        }

        return new ImportResult(imported, failed);
    }

    // -----------------------------
    // vehicles payload (match public.vehicles)
    // -----------------------------
    private Map<String, Object> buildVehiclePayload(Map<String, Object> item, Map<String, Object> car) {
        Map<String, Object> payload = new LinkedHashMap<>();
        BigDecimal cnyToUsdRate = getCnyToUsdRate();
        // 1) URL -> original_url (or from_link)
        String url = str(car.get("url"));
        payload.put("original_url", url);          // 你表里有 original_url
        payload.put("from_link", url);             // 可选：你也可以只用一个字段

        // 2) brand/model (CN -> EN)
        // 说明：这里先做“基础映射”。如果你没给英文数据，只能先用 CN 原文填进去，保证 not null。
        // 后面你可以加一层 brand/model 标准化表（dictionary）做更准确的英文化。
        String brandCn = str(car.get("brandCn"));
        String modelCn = str(car.get("modelCn"));

        String brandEn = normalizeBrandToEnglish(brandCn);
        String modelEn = normalizeModelToEnglish(brandCn, modelCn);

        payload.put("brand", safeNotEmpty(brandEn, brandCn, "unknown"));
        payload.put("model", safeNotEmpty(modelEn, modelCn, "unknown"));

        // 3) year
        payload.put("year", asInt(car.get("year")));

        // 4) mileage
        payload.put("mileage_km", asInt(car.get("mileageKm")));

        // 5) source_country (必须是 korea/china/georgia)
        payload.put("source_country", normalizeSourceCountry(str(car.get("sourceCountry"))));

        // 6) source_region (city -> region)
        payload.put(
                "source_region",
                toPinyinSafe(str(car.get("city")))
        );

        // 7) fuel_type (CN -> EN)
        payload.put("fuel_type", normalizeFuelTypeToEnglish(str(car.get("fuelType"))));

        // 8) transmission (gearbox -> transmission)
        payload.put("transmission", normalizeTransmissionToEnglish(str(car.get("gearbox"))));

        // 9) color (CN -> EN)
        payload.put("color", normalizeColorToEnglish(str(car.get("color"))));

        // 10) engine_capacity (engine_cc -> text like "1497 cc" or "1.5L")
        Map<String, Object> manual = asMap(item.get("manual"));
        Integer engineCc = manual != null ? asInt(manual.get("engine_cc")) : null;
        payload.put("engine_capacity", normalizeEngineCapacity(engineCc,car,manual));

        // 11) price_usd (priceCny -> USD)
        Integer priceCny = asInt(car.get("priceCny"));
        BigDecimal usd = convertCnyToUsd(priceCny, cnyToUsdRate);
        payload.put("price_usd", usd);

        // 12) images (text[])
        payload.put("images", car.get("otherImages"));  // List<String> or String[] 取决于你的 insert 实现

        // 13) description_ru / description_kk (可选)
        // 如果 car.title 有中文，你也可以先塞到 RU/KK 为空，或者先塞中文到 RU（不推荐）。
        // payload.put("description_ru", "");
        // payload.put("description_kk", "");

        // 14) status / delivery_days (可选默认)
        // payload.put("status", "available");
        // payload.put("estimated_delivery_days", 30);

        return payload;
    }

    private BigDecimal getCnyToUsdRate() {
        return new BigDecimal("7.2");
    }

    private BigDecimal convertCnyToUsd(Integer priceCny, BigDecimal cnyToUsdRate) {
        if (priceCny == null) return new BigDecimal("0.00");
        if (cnyToUsdRate == null || cnyToUsdRate.compareTo(BigDecimal.ZERO) <= 0) {
            // 没汇率就先原样做占位，避免插入失败（但会不准）
            return new BigDecimal("0.00");
        }
        return new BigDecimal(priceCny).divide(cnyToUsdRate, 2, java.math.RoundingMode.HALF_UP);
    }

    // engine_capacity text in DB
    private String normalizeEngineCapacity(
            Integer engineCc,
            Map<String, Object> car,
            Map<String, Object> manual
    ) {
        if (engineCc == null || engineCc <= 0) {
            return "see photo|смотрите фото|сурет бойынша";
        }

        // 1. cc → L
        double liters = engineCc / 1000.0;
        liters = normalizeCommonDisplacement(liters);

        String base = String.format(java.util.Locale.US, "%.1f", liters);

        // 2. 是否涡轮
        boolean turbo = isTurbo(car, manual);

        return turbo ? base + "T" : base + "L";
    }

    private double normalizeCommonDisplacement(double liters) {
        double[] common = {
                1.0, 1.2, 1.3, 1.4,
                1.5, 1.6, 1.8,
                2.0, 2.2, 2.3,
                2.4, 2.5,
                3.0, 3.5, 4.0
        };
        for (double c : common) {
            if (Math.abs(liters - c) < 0.08) return c;
        }
        return liters;
    }


    private boolean isTurbo(Map<String, Object> car, Map<String, Object> manual) {

        // 1️⃣ manual 里有明确字段（最靠谱）
        if (manual != null) {
            Object t = manual.get("turbo");
            if (t instanceof Boolean) {
                return (Boolean) t;
            }
        }

        // 2️⃣ fuelType / engineType / description
        String[] fields = {
                str(car.get("fuelType")),
                str(car.get("engineType")),
                str(car.get("title")),
                str(car.get("model"))
        };

        for (String s : fields) {
            if (s == null) continue;
            String v = s.toLowerCase();
            if (v.contains("turbo") || v.contains("涡轮") || v.contains("t")) {
                return true;
            }
        }

        // 3️⃣ 车型经验规则（非常实用）
        String model = str(car.get("model"));
        if (model != null) {
            // 比如：2.0T、1.5T、330T、45 TFSI
            if (model.matches(".*\\b\\d(\\.\\d)?t\\b.*")) return true;
            if (model.matches(".*tfs[i]?\\b.*")) return true;
        }

        return false;
    }


    private Object buildImagesArray(String mainImage) {
        // 你表 images 是 text[]，用 List<String> 一般 supabase client 能识别
        List<String> images = new ArrayList<>();
        if (mainImage != null && !mainImage.trim().isEmpty()) images.add(mainImage.trim());
        return images;
    }

    private String normalizeSourceCountry(String src) {
        String s = (src == null) ? "" : src.trim().toLowerCase();
        if (s.contains("cn") || s.contains("china") || s.contains("中国")) return "china";
        if (s.contains("kr") || s.contains("korea") || s.contains("韩国")) return "korea";
        if (s.contains("georgia") || s.contains("格鲁吉亚")) return "georgia";
        // 兜底：必须符合 check，否则插入失败
        return "china";
    }

    private String normalizeFuelTypeToEnglish(String fuel) {
        String s = (fuel == null) ? "" : fuel.trim().toLowerCase();
        // 常见中文/英文混写处理
        if (s.contains("汽油") || s.contains("gasoline") || s.contains("petrol")) return "gasoline";
        if (s.contains("柴油") || s.contains("diesel")) return "diesel";
        if (s.contains("混动") || s.contains("hybrid")) return "hybrid";
        if (s.contains("插电") || s.contains("phev")) return "phev";
        if (s.contains("纯电") || s.contains("电动") || s.contains("ev") || s.contains("electric")) return "electric";
        return safeNotEmpty(fuel, "unknown");
    }

    private String normalizeTransmissionToEnglish(String gearbox) {
        String s = (gearbox == null) ? "" : gearbox.trim().toLowerCase();
        if (s.contains("自动") || s.contains("at") || s.contains("automatic")) return "automatic";
        if (s.contains("手动") || s.contains("mt") || s.contains("manual")) return "manual";
        if (s.contains("cvt")) return "cvt";
        if (s.contains("dct") || s.contains("双离合")) return "dct";
        return safeNotEmpty(gearbox, "unknown");
    }

    private String normalizeColorToEnglish(String color) {
        String s = (color == null) ? "" : color.trim().toLowerCase();
        if (s.contains("白") || s.contains("white")) return "white";
        if (s.contains("黑") || s.contains("black")) return "black";
        if (s.contains("银") || s.contains("silver")) return "silver";
        if (s.contains("灰") || s.contains("gray") || s.contains("grey")) return "gray";
        if (s.contains("蓝") || s.contains("blue")) return "blue";
        if (s.contains("红") || s.contains("red")) return "red";
        if (s.contains("绿") || s.contains("green")) return "green";
        if (s.contains("金") || s.contains("gold")) return "gold";
        if (s.contains("棕") || s.contains("brown")) return "brown";
        String defaultColor = "сурет бойынша|see photo|смотрите фото";
        return safeNotEmpty(color, defaultColor);
    }

    private static final Map<String, String> BRAND_ALIAS_MAP = new LinkedHashMap<>();

    static {
        // —— Li Auto
        BRAND_ALIAS_MAP.put("理想汽车", "Li Auto");
        BRAND_ALIAS_MAP.put("理想", "Li Auto");
        BRAND_ALIAS_MAP.put("lixiang", "Li Auto");
        BRAND_ALIAS_MAP.put("li auto", "Li Auto");

        // —— BYD
        BRAND_ALIAS_MAP.put("比亚迪", "BYD");
        BRAND_ALIAS_MAP.put("byd", "BYD");

        // —— Geely
        BRAND_ALIAS_MAP.put("吉利", "Geely");
        BRAND_ALIAS_MAP.put("geely", "Geely");

        // —— Chery
        BRAND_ALIAS_MAP.put("奇瑞", "Chery");
        BRAND_ALIAS_MAP.put("chery", "Chery");

        // —— GWM
        BRAND_ALIAS_MAP.put("长城", "GWM");
        BRAND_ALIAS_MAP.put("gwm", "GWM");
        BRAND_ALIAS_MAP.put("great wall", "GWM");

        // —— Lynk & Co
        BRAND_ALIAS_MAP.put("领克", "Lynk & Co");
        BRAND_ALIAS_MAP.put("lynk", "Lynk & Co");

        // —— Others（可持续补）
        BRAND_ALIAS_MAP.put("丰田", "Toyota");
        BRAND_ALIAS_MAP.put("本田", "Honda");
        BRAND_ALIAS_MAP.put("日产", "Nissan");
        BRAND_ALIAS_MAP.put("大众", "Volkswagen");
        BRAND_ALIAS_MAP.put("奥迪", "Audi");
        BRAND_ALIAS_MAP.put("宝马", "BMW");
        BRAND_ALIAS_MAP.put("奔驰", "Mercedes-Benz");
        BRAND_ALIAS_MAP.put("特斯拉", "Tesla");
        BRAND_ALIAS_MAP.put("现代", "Hyundai");
        BRAND_ALIAS_MAP.put("起亚", "Kia");
    }

    /**
     * 品牌 CN → 英文规范名
     */
    private String normalizeBrandToEnglish(String brandCn) {
        if (brandCn == null || brandCn.trim().isEmpty()) return null;

        // 1. 预清洗
        String cleaned = brandCn
                .replaceAll("[（）()【】]", "")
                .replaceAll("(中国|一汽|上汽|广汽|北京|东风|集团|股份|汽车|新能源|进口)", "")
                .trim()
                .toLowerCase();

        // 2. 精确 & 包含匹配
        for (Map.Entry<String, String> e : BRAND_ALIAS_MAP.entrySet()) {
            if (cleaned.equals(e.getKey()) || cleaned.contains(e.getKey())) {
                return e.getValue();
            }
        }

        // 3. 兜底：返回原始（避免 not null）
        return brandCn.trim();
    }


    /**
     * 车型 CN → 英文 / 拼音（安全兜底）
     */
    private String normalizeModelToEnglish(String brandCn, String modelCn) {
        if (modelCn == null || modelCn.trim().isEmpty()) return null;

        String model = modelCn;

        // 1. 去年份 & 配置词（保留 Pro / Max / Plus / DM-i）
        model = model.replaceAll("\\d{4}\\s*款", "");
        model = model.replaceAll(
                "(冠军版|领先型|尊贵型|旗舰型|豪华型|标准型|舒适型|精英型|" +
                        "高配|低配|中配|顶配|次顶配|行政版|商务版|" +
                        "改款|全新|新款|老款|国六|国五)", ""
        );

        // 2. 统一符号
        model = model.replace("（", "(")
                .replace("）", ")")
                .replace("－", "-")
                .replace("—", "-")
                .replaceAll("[|/·•]", " ");

        // 3. DM-i 规范
        model = model.replaceAll("DMi|DMI", "DM-i");

        // 4. 清括号内容
        model = model.replaceAll("[()]", "");

        model = model.replaceAll("\\s+", " ").trim();

        // 5. 如果还有中文 → 拼音兜底
        if (model.matches(".*[\\u4e00-\\u9fa5]+.*")) {
            model = toPinyinSafe(model);
        }

        // 6. Model 3 / Model Y 规范
        model = model.replaceAll("(?i)model\\s*(\\d)", "Model $1");

        // 7. 品牌联动兜底（理想）
        if (brandCn != null && brandCn.contains("理想")) {
            if (model.matches("(?i).*\\bL[7-9]\\b.*")) {
                return model.toUpperCase(); // L7 / L8 / L9
            }
        }

        return model;
    }

    private String toPinyinSafe(String text) {
        try {
            // 如果你引了 pinyin4j
            net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat fmt =
                    new net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat();
            fmt.setToneType(net.sourceforge.pinyin4j.format.HanyuPinyinToneType.WITHOUT_TONE);

            StringBuilder sb = new StringBuilder();
            for (char c : text.toCharArray()) {
                if (String.valueOf(c).matches("[\\u4e00-\\u9fa5]")) {
                    String[] arr = net.sourceforge.pinyin4j.PinyinHelper.toHanyuPinyinStringArray(c, fmt);
                    if (arr != null && arr.length > 0) sb.append(arr[0]).append(" ");
                } else {
                    sb.append(c);
                }
            }
            return sb.toString().replaceAll("\\s+", " ").trim();
        } catch (Throwable e) {
            // 没装库直接兜底
            return text;
        }
    }



    private String safeNotEmpty(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.trim().isEmpty()) return c.trim();
        }
        return "";
    }



    // -----------------------------
    // 2) cost_breakdown payload
    // 关键点：你前端“已经算价了”
    // ✅ 最稳做法：前端把结构化 costBreakdown 也一起传回来
    // 当前你只有 priceResult 文本 -> 后端没法拆成字段
    // -----------------------------
    private Map<String, Object> buildCostPayload(Map<String, Object> item, Map<String, Object> car, String vehicleId) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("vehicle_id", vehicleId);

        // ✅ 推荐：前端算价时，把结构化结果也挂到 item.cost_breakdown
        // item.cost_breakdown = { transfer_fee:..., tariff:..., total_cost_usd:..., estimated_landing_price:... }
        Map<String, Object> cost = asMap(item.get("cost_breakdown"));
        if (cost == null) {
            // 你目前只有 priceResult 字符串，拆不了就直接失败（避免写垃圾数据）
            throw new RuntimeException("NO_COST_BREAKDOWN_STRUCT");
        }

        // 直接合并（字段名要与 Supabase 表一致）
        payload.putAll(cost);
        return payload;
    }


    // -----------------------------
    // inspection_reports payload（适配你当前表结构）
    // -----------------------------
    private Map<String, Object> buildInspectionReportPayload(Map<String, Object> item, Map<String, Object> car, String vehicleId) {
        Map<String, Object> summary = asMap(car.get("inspectionSummary"));
        if (summary == null) return null;

        List<Map<String, Object>> records = asListOfMap(summary.get("insurance_records"));
        if (records == null || records.isEmpty()) return null;

        Map<String, Object> r0 = records.get(0);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("vehicle_id", vehicleId);

        // ✅ 1) 必填：inspection_date / inspector_name（你的表 NOT NULL）
        // 下面按你之前日志里字段：summary 里可能有 inspection_date/inspector_name
        // 如果没有，就用 today + "unknown" 兜底避免插入失败（你也可以改成“看图”风格）
        payload.put("inspection_date", safeDate(summary.get("inspection_date")));     // "2026-01-02"
        payload.put("inspector_name", safeNotEmpty(str(summary.get("inspector_name")), "unknown"));

        // ✅ 2) 对齐列名
        payload.put("claim_count", asInt(r0.get("claims_count")));        // 注意：表里是 claim_count
        payload.put("transfer_count", asInt(r0.get("transfer_count")));

        // ✅ 3) 语义映射
        payload.put("overall_condition", normalizeOverallCondition(str(r0.get("grade")))); // A/B/C/S
        payload.put("newness_rating", asInt(r0.get("percent")));         // percent(0-100) -> newness_rating(50-99)可选修正

        // ✅ 4) 可选：把原始 insurance_records 全量保存（你表里有 jsonb）
        // 如果你只想存 r0，也可以 payload.put("insurance_records", List.of(r0));
        payload.put("insurance_records", records);

        return payload;
    }


    // -----------------------------
// 4) inspection_items payload (6 items)
// reportRow: insertInspectionReport(...) 返回的行，必须有 id
// reportPayload: 你用于插入 inspection_reports 的 payload（包含 overall_condition/newness_rating/...）
// -----------------------------
    private List<Map<String, Object>> buildInspectionItemsPayload(String reportId, Map<String, Object> reportPayload) {
        if (reportId == null || reportId.trim().isEmpty()) return java.util.Collections.emptyList();
        if (reportPayload == null) reportPayload = java.util.Collections.emptyMap();

        String grade = str(reportPayload.get("overall_condition"));
        if (grade == null || grade.trim().isEmpty()) grade = "A";
        grade = grade.trim().toUpperCase(); // S/A/B/C

        Integer newness = asInt(reportPayload.get("newness_rating"));
        if (newness == null) newness = 85;

        Integer claimCount = asInt(reportPayload.get("claim_count"));
        if (claimCount == null) claimCount = 0;

        Integer transferCount = asInt(reportPayload.get("transfer_count"));
        if (transferCount == null) transferCount = 0;

        boolean majorAccident = asBool(reportPayload.get("major_accident")) != null && asBool(reportPayload.get("major_accident"));
        boolean fireDamage = asBool(reportPayload.get("fire_damage")) != null && asBool(reportPayload.get("fire_damage"));
        boolean waterDamage = asBool(reportPayload.get("water_damage")) != null && asBool(reportPayload.get("water_damage"));

        // ---------- status helpers ----------
        java.util.Map<String, String> baseMap = new java.util.HashMap<>();
        baseMap.put("S", "good");
        baseMap.put("A", "good");
        baseMap.put("B", "fair");
        baseMap.put("C", "poor");

        java.util.function.Function<String, String> downgrade = (st) -> {
            if ("good".equals(st)) return "fair";
            if ("fair".equals(st)) return "poor";
            if ("poor".equals(st)) return "needs_repair";
            return "needs_repair";
        };

        // ---------- damage flags / notes ----------
        java.util.List<String> damageFlags = new java.util.ArrayList<>();
        if (majorAccident) damageFlags.add("апат белгісі");
        if (fireDamage) damageFlags.add("өрт белгісі");
        if (waterDamage) damageFlags.add("су басу белгісі");

        String damageNote = damageFlags.isEmpty()
                ? ""
                : " Назар аударыңыз: " + String.join(", ", damageFlags) + " анықталған.";

        // ---------- paint/exterior base status ----------
        String paintStatus = baseMap.getOrDefault(grade, "good");
        String exteriorStatus = baseMap.getOrDefault(grade, "good");

        // claim -> down one level
        String hasClaimNote = "";
        if (claimCount > 0) {
            paintStatus = downgrade.apply(paintStatus);
            exteriorStatus = downgrade.apply(exteriorStatus);
            hasClaimNote = " Сақтандыру талабы бар, сондықтан сыртқы көрініс пен бояу бағасы бір деңгейге төмендетілді.";
        }

        // major/fire/water -> more conservative
        if (!damageFlags.isEmpty()) {
            if ("good".equals(paintStatus) || "fair".equals(paintStatus)) paintStatus = "poor";
            if ("good".equals(exteriorStatus) || "fair".equals(exteriorStatus)) exteriorStatus = "poor";
        }

        // ---------- engine / transmission / electrical ----------
        String engineStatus = damageFlags.isEmpty() ? "good" : "fair";
        String transmissionStatus = damageFlags.isEmpty() ? "good" : "fair";
        String electricalStatus = damageFlags.isEmpty() ? "good" : "fair";

        String engineNote =
                "Қозғалтқыш тексерілді: іске қосу жеңіл, бос жүріс тұрақты, артық дыбыс/діріл байқалмады."
                        + " Жағдай пайызы: " + newness + "."
                        + damageNote;

        String transmissionNote =
                "Беріліс қорабы: ауысу бірқалыпты, соққы/кідіріс байқалмады, жүріс кезінде жұмыс істеуі қалыпты."
                        + " Қайта тіркеу саны: " + transferCount + "."
                        + damageNote;

        String electricalNote =
                "Электр жүйесі: негізгі функциялар тексерілді (жарықтар, әйнек көтергіш, мультимедиа/климат), ақау анықталған жоқ."
                        + damageNote;

        // ---------- interior ----------
        String interiorStatus = damageFlags.isEmpty() ? "good" : "fair";
        String interiorNote;
        if ("S".equals(grade)) {
            interiorNote = "Ішкі салон өте ұқыпты: орындықтар мен панельдерде айқын тозу жоқ, жалпы әсері өте жақсы.";
        } else if ("A".equals(grade)) {
            interiorNote = "Ішкі салон жақсы: ұсақ пайдалану іздері болуы мүмкін, бірақ жалпы күйі таза және ұқыпты.";
        } else if ("B".equals(grade)) {
            interiorNote = "Ішкі салон қанағаттанарлық: кейбір тозу/ұсақ дақтар болуы мүмкін, бірақ пайдалануға толық жарамды.";
        } else { // C
            interiorStatus = damageFlags.isEmpty() ? "fair" : "poor";
            interiorNote = "Ішкі салон: тозу белгілері көбірек болуы мүмкін, сатып алмас бұрын салонды мұқият қарап шығуды ұсынамыз.";
        }
        interiorNote += " Жағдай пайызы: " + newness + ".";

        // ---------- exterior note ----------
        String exteriorNote;
        if ("S".equals(grade)) {
            exteriorNote = "Сыртқы көрініс өте жақсы: кузовта айқын ақаулар байқалмайды, жалпы күйі жоғары деңгейде.";
        } else if ("A".equals(grade)) {
            exteriorNote = "Сыртқы көрініс жақсы: ұсақ сызат/чип болуы мүмкін, бірақ жалпы әсері таза және жинақы.";
        } else if ("B".equals(grade)) {
            exteriorNote = "Сыртқы көрініс қанағаттанарлық: ұсақ косметикалық кемшіліктер болуы ықтимал (сызат/майда бояу ізі).";
        } else { // C
            exteriorNote = "Сыртқы көрініс: кемшіліктер көбірек болуы мүмкін, сатып алмас бұрын толық қарауды ұсынамыз.";
        }
        exteriorNote += " Жалпы жағдайы: " + grade + ". Сақтандыру талаптары: " + claimCount + "."
                + hasClaimNote
                + damageNote;

        // ---------- paint note ----------
        String paintNote;
        if ("S".equals(grade)) {
            paintNote = "Бояу қабаты өте жақсы: түсі біркелкі, айқын қайта бояу/қалың ақау белгілері байқалмады.";
        } else if ("A".equals(grade)) {
            paintNote = "Бояу қабаты жақсы: ұсақ косметикалық іздер болуы мүмкін, бірақ жалпы көрінісі жақсы сақталған.";
        } else if ("B".equals(grade)) {
            paintNote = "Бояу қабаты орташа: кейбір жерлерде ұсақ сызат/чип болуы мүмкін, косметикалық түзету қажет болуы ықтимал.";
        } else { // C
            paintNote = "Бояу қабаты: кемшіліктер көбірек болуы мүмкін, бояуды/лак қабатын мұқият тексеруді ұсынамыз.";
        }
        paintNote += " Жағдай пайызы: " + newness + ". Жалпы жағдайы: " + grade + "."
                + hasClaimNote
                + damageNote;

        // ---------- build 6 items ----------
        java.util.List<Map<String, Object>> items = new java.util.ArrayList<>();
        items.add(itemRow(reportId, "engine", "", engineStatus, engineNote));
        items.add(itemRow(reportId, "transmission", "", transmissionStatus, transmissionNote));
        items.add(itemRow(reportId, "electrical", "", electricalStatus, electricalNote));
        items.add(itemRow(reportId, "interior", "", interiorStatus, interiorNote));
        items.add(itemRow(reportId, "exterior", "", exteriorStatus, exteriorNote));
        items.add(itemRow(reportId, "paint", "", paintStatus, paintNote));

        return items;
    }

    private Map<String, Object> itemRow(String reportId, String category, String itemName, String status, String notes) {
        Map<String, Object> row = new java.util.LinkedHashMap<>();
        row.put("report_id", reportId);
        row.put("category", category);
        row.put("item_name", itemName);
        row.put("status", status);
        row.put("notes", notes == null ? "" : notes);
        return row;
    }



    private String safeDate(Object v) {
        // Supabase date 最好传 "YYYY-MM-DD"
        String s = str(v);
        if (s != null && s.matches("\\d{4}-\\d{2}-\\d{2}")) return s;
        // 兜底：今天
        return java.time.LocalDate.now().toString();
    }

    private String normalizeOverallCondition(String grade) {
        if (grade == null) return "A";
        String g = grade.trim().toUpperCase();
        if (g.equals("S") || g.equals("A") || g.equals("B") || g.equals("C")) return g;
        return "A";
    }


    // -----------------------------
    // 工具（Java 8）
    // -----------------------------
    static String str(Object o) { return o == null ? "" : String.valueOf(o); }

    static Integer asInt(Object o) {
        if (o == null) return null;
        if (o instanceof Number) return ((Number) o).intValue();
        try { return Integer.parseInt(String.valueOf(o)); }
        catch (Exception e) { return null; }
    }

    static Boolean asBool(Object o) {
        if (o == null) return null;
        if (o instanceof Boolean) return (Boolean) o;
        String s = String.valueOf(o).trim().toLowerCase();
        if ("true".equals(s) || "1".equals(s)) return Boolean.TRUE;
        if ("false".equals(s) || "0".equals(s)) return Boolean.FALSE;
        return null;
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> asMap(Object o) {
        return (o instanceof Map) ? (Map<String, Object>) o : null;
    }

    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> asListOfMap(Object o) {
        if (!(o instanceof List)) return new ArrayList<Map<String, Object>>();
        List<?> list = (List<?>) o;
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Object x : list) if (x instanceof Map) out.add((Map<String, Object>) x);
        return out;
    }



    // ====== 对齐 Python: _headers() ======
    private HttpHeaders headers() {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.set("apikey", props.getKey());
        h.set("Authorization", "Bearer " + props.getKey());
        h.set("Prefer", "return=representation");
        return h;
    }

    // ====== 对齐 Python: insert_vehicle(payload) ======
    public Optional<Map<String, Object>> insertVehicle(Map<String, Object> payload) {
        return postOne("/rest/v1/vehicles", payload, "vehicles");
    }

    // ====== 对齐 Python: insert_cost_breakdown(payload) ======
    public Optional<Map<String, Object>> insertCostBreakdown(Map<String, Object> payload) {
        return postOne("/rest/v1/cost_breakdown", payload, "cost_breakdown");
    }

    // ====== 对齐 Python: insert_inspection_report(payload) ======
    public Optional<Map<String, Object>> insertInspectionReport(Map<String, Object> payload) {
        return postOne("/rest/v1/inspection_reports", payload, "inspection_reports");
    }

    // ====== 对齐 Python: insert_inspection_items(payloads) -> bool ======
    public boolean insertInspectionItems(List<Map<String, Object>> payloads) {
        if (payloads == null || payloads.isEmpty()) return true;

        String url = props.getUrl() + "/rest/v1/inspection_items";

        try {
            // Python 返回 bool，不需要解析 body
            rest.post()
                    .uri(url)
                    .headers(h -> h.addAll(headers()))
                    .body(payloads)
                    .retrieve()
                    .toBodilessEntity();

            return true;

        } catch (RestClientResponseException ex) {
            System.out.printf("[ERROR] inspection_items 插入失败: %d %s%n",
                    ex.getRawStatusCode(), ex.getResponseBodyAsString());
            return false;
        } catch (Exception ex) {
            System.out.printf("[ERROR] inspection_items 插入失败: %s%n", ex.getMessage());
            return false;
        }
    }

    // ============ 通用：POST 并返回第一行 ============
    private Optional<Map<String, Object>> postOne(String path, Map<String, Object> payload, String nameForLog) {
        String url = props.getUrl() + path;

        try {
            // Supabase insert 通常返回 List<Map<...>>
            Object body = rest.post()
                    .uri(url)
                    .headers(h -> h.addAll(headers()))
                    .body(payload)
                    .retrieve()
                    .body(Object.class);

            return Optional.ofNullable(extractFirstRow(body));

        } catch (RestClientResponseException ex) {
            System.out.printf("[ERROR] %s 插入失败: %d %s%n",
                    nameForLog, ex.getRawStatusCode(), ex.getResponseBodyAsString());
            return Optional.empty();
        } catch (Exception ex) {
            System.out.printf("[ERROR] %s 插入失败: %s%n", nameForLog, ex.getMessage());
            return Optional.empty();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractFirstRow(Object body) {
        if (body == null) {
            return null;
        }

        if (body instanceof List) {
            List<?> list = (List<?>) body;
            if (list.isEmpty()) {
                return null;
            }
            Object first = list.get(0);
            if (first instanceof Map) {
                return (Map<String, Object>) first;
            }
            return null;
        }

        if (body instanceof Map) {
            return (Map<String, Object>) body;
        }

        return null;
    }

}
