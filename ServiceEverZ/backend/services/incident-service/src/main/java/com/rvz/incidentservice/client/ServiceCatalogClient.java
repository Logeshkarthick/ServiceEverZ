package com.rvz.incidentservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Feign client for service-catalog (category / sub-category names).
 * Uses the same list endpoints the frontend catalog browser uses
 * (GET /categories, GET /subcategories?categoryId=), which return [{id, name, ...}].
 */
@FeignClient(name = "service-catalog", url = "${service.catalog.base-url}")
public interface ServiceCatalogClient {

    @GetMapping("/api/service-catalog/categories")
    Object getCategories(@RequestParam("activeOnly") boolean activeOnly);

    @GetMapping("/api/service-catalog/subcategories")
    Object getSubcategories(@RequestParam("categoryId") Long categoryId,
                            @RequestParam("activeOnly") boolean activeOnly);
}
