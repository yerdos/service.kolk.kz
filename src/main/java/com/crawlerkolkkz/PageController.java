package com.crawlerkolkkz;

import com.crawlerkolkkz.model.CarData;
import com.crawlerkolkkz.model.Dtos;
import com.crawlerkolkkz.parser.CarValidator;
import com.crawlerkolkkz.parser.DriverFactory;
import com.crawlerkolkkz.parser.GuaziParser;
import com.crawlerkolkkz.parser.ICarParser;
import com.crawlerkolkkz.service.CarService;
import org.openqa.selenium.WebDriver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import com.crawlerkolkkz.model.Dtos.*;

import java.util.*;
import java.util.stream.Collectors;

@Controller
public class PageController {

    private final InMemoryStore store = new InMemoryStore();

    private final DriverFactory driverFactory = new DriverFactory();
    private final ICarParser parser = new GuaziParser();
    private final CarValidator validator = new CarValidator();
    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("items", store.items);
        return "index";
//        return "redirect:/index.html";
    }

    // -------------------------
    // API: Crawl
    // -------------------------
    @PostMapping(value = "/api/crawl", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ApiResp<List<Dtos.ItemDto>> crawlApi(@RequestBody CrawlReq req) {

        List<String> urls = Arrays.stream(Optional.ofNullable(req.urls).orElse("").split("\\r?\\n"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .collect(Collectors.toList());

        store.reset(urls);
        if (store.items.isEmpty()) return ApiResp.ok(toDtos(store.items));

        WebDriver driver = driverFactory.create();
        try {
            for (InMemoryStore.Item item : store.items) {
                try {
                    CarData data = parser.parse(item.url, driver);

                    item.title = nvl(data.title);
                    item.year = data.year != null ? data.year : 0;
                    item.mileage = data.mileageKm != null ? data.mileageKm : 0;
                    item.car = data;
                    // 抓到排量就自动填 manual
                    if (data.displacementCm3 != null && data.displacementCm3 > 0) {
                        item.manual.put("engine_cc", String.valueOf(data.displacementCm3));
                    }

                    item.crawlError = "";
                } catch (Exception ex) {
                    item.title = "";
                    item.year = 0;
                    item.mileage = 0;
                    item.crawlError = "CRAWL_FAILED";
                }
            }
        } finally {
            try { driver.quit(); } catch (Exception ignore) {}
        }

        return ApiResp.ok(toDtos(store.items));
    }

    private static String nvl(String s) { return s == null ? "" : s; }

    private static ItemDto toDto(InMemoryStore.Item i) {
        return new ItemDto(
                i.id, i.url,
                nvl(i.title), i.year, i.mileage,i.car,
                i.manual,
                nvl(i.priceResult),
                i.priceOk,
                nvl(i.crawlError)
        );
    }

    private static List<ItemDto> toDtos(List<InMemoryStore.Item> items) {
        return items.stream().map(PageController::toDto).collect(Collectors.toList());
    }

    @PostMapping("/manual/{id}")
    public String manual(@PathVariable String id,
                         @RequestParam("engine_cc") String engineCc) {
        for (InMemoryStore.Item i : store.items) {
            if (i.id.equals(id)) {
                i.manual.put("engine_cc", engineCc);
                i.status = "VALID";
                i.issues = "";
            }
        }
        return "redirect:/";
    }



    @PostMapping(value = "/api/manual/{id}", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    @ResponseBody
    public Map<String, Object> manualApiForm(
            @PathVariable String id,
            @RequestParam(value = "engine_cc", required = false) String engineCc
    ) {
        Map<String, Object> result = new HashMap<>();

        if (engineCc == null || engineCc.trim().isEmpty()) {
            result.put("ok", false);
            result.put("error", "engine_cc is required");
            return result;
        }

        boolean found = false;
        for (InMemoryStore.Item i : store.items) {
            if (i.id.equals(id)) {
                i.manual.put("engine_cc", engineCc.trim());
                i.status = "VALID";
                i.issues = "";
                found = true;
                break;
            }
        }

        result.put("ok", true);
        result.put("found", found);
        result.put("id", id);
        result.put("engine_cc", engineCc.trim());
        return result;
    }

    @PostMapping(value = "/api/manual/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public Map<String, Object> manualApiJson(
            @PathVariable("id") String id,
            @RequestBody(required = false) Map<String, Object> body
    ) {
        Map<String, Object> result = new HashMap<>();

        String engineCc = null;
        if (body != null && body.get("engine_cc") != null) {
            engineCc = String.valueOf(body.get("engine_cc"));
        }

        if (engineCc == null || engineCc.trim().isEmpty()) {
            result.put("ok", false);
            result.put("error", "engine_cc is required");
            return result;
        }

        boolean found = false;
        for (InMemoryStore.Item i : store.items) {
            if (i.id.equals(id)) {
                i.manual.put("engine_cc", engineCc.trim());
                i.status = "VALID";
                i.issues = "";
                found = true;
                break;
            }
        }

        result.put("ok", true);
        result.put("found", found);
        return result;
    }





    @PostMapping("/price")
    public String price() {
        for (InMemoryStore.Item i : store.items) {
            if ("VALID".equals(i.status)) {
                i.priceResult = "LandingPrice=21060000";
                i.status = "PRICE_OK";
            }
        }
        return "redirect:/";
    }


    @Autowired
    private CarService carService;
    @PostMapping("/api/import")
    @ResponseBody
    public Map<String, Object> importData(@RequestBody Map<String, Object> body) {
        Object itemsObj = body.get("items");
        List<Map<String, Object>> items = carService.asListOfMap(itemsObj);

        CarService.ImportResult result = carService.importItems(items);

        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("ok", true);
        resp.put("error", null);

        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("imported", result.getImported());
        data.put("failed", result.getFailed());
        resp.put("data", data);
        return resp;
    }
}