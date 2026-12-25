package com.shopflow.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.shopflow.support.Browser;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"shopflow.pod-name=shopflow-blue-0", "shopflow.deployment-color=blue"})
class CategoryPagesTest {

    @LocalServerPort
    int port;

    Browser browser;

    @BeforeEach
    void openBrowser() {
        browser = Browser.signedIn(port);
    }

    @ParameterizedTest
    @CsvSource({
        "/,            Electronics, Wireless Headphones",
        "/electronics, Electronics, Wireless Headphones",
        "/grocery,     Grocery,     Basmati Rice",
        "/clothing,    Clothing,    Cotton T-Shirt"
    })
    void categoryPageShowsItsProducts(String path, String heading, String product) {
        HttpResponse<String> page = browser.get(path);

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains(heading, product, "₹", "Add to cart");
    }

    @Test
    void everyPageHasBrandingAndTheCategoryMenu() {
        String body = browser.get("/grocery").body();

        assertThat(body).contains("ShopFlow", "href=\"/\"", "href=\"/grocery\"", "href=\"/clothing\"");
    }

    @Test
    void pageShowsTheVersionButNotThePodOrSlot() {
        String body = browser.get("/").body();

        assertThat(body).contains("Version 1.0.0").doesNotContain("shopflow-blue-0", "Slot", "slot-blue");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/grocery", "/clothing"})
    void everyCategoryHasEightProductsWithPicturesThatLoad(String path) {
        List<String> pictures = Pattern.compile("<img[^>]* src=\"([^\"]+)\"").matcher(browser.get(path).body())
                .results().map(match -> match.group(1)).toList();

        assertThat(pictures).hasSize(8).doesNotHaveDuplicates().allSatisfy(picture -> {
            HttpResponse<String> image = browser.get(picture);
            assertThat(image.statusCode()).isEqualTo(200);
            assertThat(image.headers().firstValue("Content-Type")).contains("image/jpeg");
        });
    }

    @Test
    void productPageShowsNameDescriptionCategoryAndPrice() {
        HttpResponse<String> page = browser.get("/products/ELEC-101");

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("Wireless Headphones", "noise cancellation", "Electronics", "4,999.00",
                "/images/products/ELEC-101.jpg");
    }

    @Test
    void unknownProductIsNotFound() {
        assertThat(browser.get("/products/NOPE-999").statusCode()).isEqualTo(404);
    }

    @Test
    void stylesheetIsServed() {
        assertThat(browser.get("/css/shopflow.css").statusCode()).isEqualTo(200);
    }

    @Test
    void everyPhotoIsCreditedEvenForVisitorsWhoAreNotSignedIn() {
        HttpResponse<String> page = new Browser(port).get("/credits");

        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("Photo credits", "commons.wikimedia.org", "Wireless Headphones",
                "Basmati Rice", "Cotton T-Shirt");
        assertThat(page.body().split("class=\"credit\"", -1)).hasSizeGreaterThanOrEqualTo(25);
        assertThat(browser.get("/").body()).contains("href=\"/credits\"");
    }
}
