package com.crawlerkolkkz.model;

import java.util.List;
import java.util.Map;

public class Dtos {

    // ---------- ApiResp ----------
    public static class ApiResp<T> {
        public boolean ok;
        public String error;
        public T data;

        public ApiResp() {}

        public ApiResp(boolean ok, String error, T data) {
            this.ok = ok;
            this.error = error;
            this.data = data;
        }

        public static <T> ApiResp<T> ok(T data) {
            return new ApiResp<>(true, null, data);
        }

        public static <T> ApiResp<T> fail(String err) {
            return new ApiResp<>(false, err, null);
        }
    }

    // ---------- Requests ----------
    public static class CrawlReq {
        public String urls;
        public CrawlReq() {}
        public CrawlReq(String urls) { this.urls = urls; }
    }

    public static class ManualReq {
        public String engine_cc;
        public ManualReq() {}
        public ManualReq(String engine_cc) { this.engine_cc = engine_cc; }
    }

    public static class PriceReq {
        public List<String> ids;
        public PriceReq() {}
        public PriceReq(List<String> ids) { this.ids = ids; }
    }

    public static class ImportReq {
        public List<String> ids;
        public ImportReq() {}
        public ImportReq(List<String> ids) { this.ids = ids; }
    }

    // ---------- Responses ----------
    public static class PriceResult {
        public String id;
        public String priceResult;
        public boolean priceOk;
        public String reason;

        public PriceResult() {}

        public PriceResult(String id, String priceResult, boolean priceOk, String reason) {
            this.id = id;
            this.priceResult = priceResult;
            this.priceOk = priceOk;
            this.reason = reason;
        }
    }

    public static class ImportResult {
        public int imported;
        public List<String> failed;

        public ImportResult() {}

        public ImportResult(int imported, List<String> failed) {
            this.imported = imported;
            this.failed = failed;
        }
    }

    public static class ItemDto {
        public String id;
        public String url;
        public String title;
        public int year;
        public int mileage;
        public Map<String, String> manual;
        public String priceResult;
        public Boolean priceOk;
        public String crawlError;
        /** 抓到的完整车辆数据 */
        public CarData car;

        public ItemDto() {}

        public ItemDto(String id, String url, String title, int year, int mileage,CarData car,
                       Map<String, String> manual, String priceResult, Boolean priceOk, String crawlError) {
            this.id = id;
            this.url = url;
            this.title = title;
            this.year = year;
            this.mileage = mileage;
            this.manual = manual;
            this.priceResult = priceResult;
            this.priceOk = priceOk;
            this.crawlError = crawlError;
            this.car = car;
        }
    }
}

