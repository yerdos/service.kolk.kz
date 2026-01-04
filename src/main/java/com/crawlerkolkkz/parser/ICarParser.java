package com.crawlerkolkkz.parser;

import com.crawlerkolkkz.model.CarData;
import org.openqa.selenium.WebDriver;

public interface ICarParser {
    public CarData parse(String url, WebDriver driver);
}
