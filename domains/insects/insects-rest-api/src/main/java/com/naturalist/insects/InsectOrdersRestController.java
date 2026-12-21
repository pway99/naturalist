package com.naturalist.insects;

import com.naturalist.data.PageRequest;
import com.naturalist.infrastructure.RestApi;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;

/**
 * The orders screen for the naturalist app: {@code GET /api/v1/insects/orders?page=N}, the {@link InsectOrdersView}
 * {@link InsectViewQuery#ordersView} builds, a page at a time (ADR-030 D4).
 */
@RestController
@RestApi
class InsectOrdersRestController {

    private static final Observer observer = Observer.forClass(InsectOrdersRestController.class);

    private final InsectViewQuery viewQuery;

    InsectOrdersRestController(InsectViewQuery viewQuery) {
        this.viewQuery = Objects.requireNonNull(viewQuery, "viewQuery");
    }

    /**
     * The page {@code page} of the orders, the first when absent. The answer is the same for every visitor, and is
     * checked again on every visit so a catalogue edit shows at once.
     */
    @GetMapping(value = "/api/v1/insects/orders", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<InsectOrdersView> orders(@RequestParam(name = "page", defaultValue = "0") Integer page) {
        // a page below the first is read as the first: a caller's bad link, not a defect of ours
        boolean pageRefused = observer.arguments("orders", i -> i
                .atLeast(page, 0, "page"))
                .observe(Level.INFO)
                .isNotValid();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noCache())
                .body(viewQuery.ordersView(PageRequest.console(pageRefused ? 0 : page)));
    }
}
