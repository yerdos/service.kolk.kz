package com.crawlerkolkkz.parser;

import com.crawlerkolkkz.model.CarData;
import com.crawlerkolkkz.tools.Regexes;
import lombok.var;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

public class GuaziParser implements ICarParser {

    @Override
    public CarData parse(String url, WebDriver driver) {
        CarData d = new CarData();
        d.url = url;

        driver.get(url);
        new WebDriverWait(driver, Duration.ofSeconds(15))
                .until(ExpectedConditions.presenceOfElementLocated(By.tagName("body")));

        String bodyText = driver.findElement(By.tagName("body")).getText();
        String html = driver.getPageSource();

        // 1) title
        String titleText = tryText(driver, By.cssSelector("h1.car-base-info__title"));
        if (titleText == null || titleText.trim().isEmpty()) {
            titleText = tryText(driver, By.tagName("h1"));
        }
        if (titleText == null || titleText.trim().isEmpty()) {
            titleText = driver.getTitle();
        }
        d.title = titleText != null ? titleText.trim() : "";

        // 2) brand/model（对齐 parse_title_brand_model）
        String[] bm = Regexes.parseTitleBrandModel(d.title);
        d.brandCn = bm[0];
        d.modelCn = bm[1];

        // 3) year（关键修复：用 modelCn，不要用整个 title）
        d.year = Regexes.parseYear(bodyText, d.modelCn);

        // 4) mileage
        d.mileageKm = Regexes.parseMileageKm(bodyText);

        // 5) price
        d.priceCny = Regexes.parsePriceCnyFromHtml(html);
        if (d.priceCny == null) d.priceCny = Regexes.parsePriceCny(bodyText);

        // 6) city（对齐 parse_city：2 selector + 2 regex）
        d.city = Regexes.parseCity(driver, bodyText);

        // 7) fuel/gearbox/color/sourceCountry（对齐 guess_*）
        d.fuelType = Regexes.guessFuelType(bodyText);
        d.gearbox = Regexes.guessGearbox(bodyText);
        d.color = Regexes.guessColor(bodyText);
        d.sourceCountry = Regexes.guessSourceCountry(bodyText);

        // 8) displacement
        d.displacementRaw = Regexes.guessDisplacement(bodyText);
        d.displacementCm3 = Regexes.normalizeEngineDisplacementCm3(d.displacementRaw);

        // 9) images（对齐 parse_images）
        Regexes.Images imgs = Regexes.parseImages(driver);
        d.mainImage = imgs.main;
        d.otherImages = imgs.others;

        // 10) inspection summary（对齐 parse_inspection_summary）
        // 你 Python 用 html 优先，否则 bodyText
        d.inspectionSummary = Regexes.parseInspectionSummary(html);
        if (d.inspectionSummary == null) {
            d.inspectionSummary = Regexes.parseInspectionSummary(bodyText);
        }

        return d;
    }


    private String tryText(WebDriver driver, By by) {
        try {
            var el = driver.findElement(by);
            var t = el.getText();
            return t == null ? null : t.trim();
        } catch (Exception e) {
            return null;
        }
    }
}

