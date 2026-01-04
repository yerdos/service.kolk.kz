package com.crawlerkolkkz.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Data
public class CarData {
    public String url;

    public String title;

    public String brandCn;
    public String modelCn;

    public Integer year;
    public Integer mileageKm;

    public Long priceCny;

    public String city;

    public String fuelType;     // 汽油/柴油/纯电动/混合动力/增程式混合动力
    public String gearbox;      // 自动/手动/双离合
    public String color;        // 黑色/白色...

    public String displacementRaw; // 1.5T/2.0L
    public Integer displacementCm3;

    public String sourceCountry; // china/korea/georgia

    public String mainImage;
    public java.util.List<String> otherImages = new java.util.ArrayList<>();

    public java.util.Map<String, Object> inspectionSummary; // 对齐 Python dict
}
