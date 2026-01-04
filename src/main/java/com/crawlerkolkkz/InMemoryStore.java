package com.crawlerkolkkz;

import com.crawlerkolkkz.model.CarData;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryStore {

    public static class Item {
        public String id = UUID.randomUUID().toString();
        public String url;
        public String title;
        public Integer year;
        public Integer mileage;
        public String status = "INVALID"; // INVALID / VALID / PRICE_OK
        public String issues = "";
        public String priceResult = "";
        public Map<String, String> manual = new HashMap<>();
        public String crawlError="";
        public Boolean priceOk = null;
        /** 完整抓取结果 */
        public CarData car;
    }

    public List<Item> items = Collections.synchronizedList(new ArrayList<>());

    public void reset(List<String> urls) {
        items.clear();
        for (String u : urls) {
            Item i = new Item();
            i.url = u;
            i.issues = "NOT_CRAWLED";
            items.add(i);
        }
    }
}