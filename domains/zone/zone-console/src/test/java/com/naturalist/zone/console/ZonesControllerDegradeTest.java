package com.naturalist.zone.console;

import com.naturalist.account.AccountName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.naturalist.Naturalist;
import com.naturalist.naturalist.NaturalistEntityCollections.NaturalistCollection;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.naturalist.NaturalistQuery;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneQuery;
import com.naturalist.zone.ZoneSharing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ConcurrentModel;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The zone list degrades, and says so in a count: a failed owner-handle lookup shows "Another naturalist", and a
 * failed zone-list read shows no zones. The zone page and the writes do not degrade: a failed read there is an error.
 */
class ZonesControllerDegradeTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ZonesControllerTestConfig.DATABASE;

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static final NaturalistName DELIA = NaturalistName.of("delia-durrell");

    /** Owner handles that cannot be read. */
    private static final class DownNaturalistQuery implements NaturalistQuery {
        @Override
        public Optional<Naturalist> byAccount(AccountName account) {
            throw new IllegalStateException("the naturalists lookup is down");
        }

        @Override
        public Optional<Naturalist> getByName(NaturalistName name) {
            throw new IllegalStateException("the naturalists lookup is down");
        }

        @Override
        public NaturalistCollection findByNameSet(Set<NaturalistName> nameSet) {
            throw new IllegalStateException("the naturalists lookup is down");
        }

        @Override
        public Page<Naturalist> findPage(PageRequest pageRequest) {
            throw new IllegalStateException("the naturalists lookup is down");
        }
    }

    /** The zone query with the visible-zones read failing. */
    private static ZoneQuery zonesDown() {
        ZoneQuery real = ZonesControllerTestConfig.ZONES.zoneQuery();
        ZoneQuery.InfoQuery info = (ZoneQuery.InfoQuery) Proxy.newProxyInstance(
                ZoneQuery.InfoQuery.class.getClassLoader(), new Class<?>[]{ZoneQuery.InfoQuery.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("visibleTo")) {
                        throw new IllegalStateException("the zone read is down");
                    }
                    try {
                        return method.invoke(real.info(), args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        return (ZoneQuery) Proxy.newProxyInstance(ZoneQuery.class.getClassLoader(), new Class<?>[]{ZoneQuery.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("info")) {
                        return info;
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    private static MockHttpServletRequest patrick() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("naturalist.currentNaturalistName", "patrick-way");
        return request;
    }

    @Test
    void list_whenOwnerHandlesFail_showsAnotherNaturalist_andCountsIt() {
        ZonesControllerTestConfig.ZONES.zoneCommand().share(DELIA, TestZoneIdentifiers.Zone.DeliaPond.id,
                ZoneSharing.EVERYONE);
        ZonesController controller = new ZonesController(ZonesControllerTestConfig.ZONES.zoneQuery(),
                ZonesControllerTestConfig.ZONES.zoneCommand(), new DownNaturalistQuery(),
                ZonesControllerTestConfig.IMAGE_STORE);
        ConcurrentModel model = new ConcurrentModel();

        String view = controller.list(patrick(), model);

        assertThat(view).isEqualTo("zone/list");
        assertThat(model.getAttribute("page")).isInstanceOfSatisfying(ZoneViews.ListPage.class, page -> {
            assertThat(page.yours()).isNotEmpty();
            assertThat(page.shared()).hasSize(1);
            assertThat(page.shared().get(0).name()).isEqualTo("Pond");
            assertThat(page.shared().get(0).owner()).isEqualTo(ZonesController.UNKNOWN_OWNER);
        });
        assertThat(counts.counted().stream().map(ObserverCount::name))
                .anyMatch(name -> name != null && name.contains("ownerHandleLookup"));
    }

    @Test
    void zonePage_whenOwnerHandleFails_stillRenders_andCountsIt() {
        ZonesControllerTestConfig.ZONES.zoneCommand().share(DELIA, TestZoneIdentifiers.Zone.DeliaPond.id,
                ZoneSharing.EVERYONE);
        ZonesController controller = new ZonesController(ZonesControllerTestConfig.ZONES.zoneQuery(),
                ZonesControllerTestConfig.ZONES.zoneCommand(), new DownNaturalistQuery(),
                ZonesControllerTestConfig.IMAGE_STORE);
        ConcurrentModel model = new ConcurrentModel();
        MockHttpServletResponse response = new MockHttpServletResponse();

        String view = controller.zonePage(TestZoneIdentifiers.Zone.DeliaPond.id, null, null, null, patrick(), response, model);

        assertThat(view).isEqualTo("zone/zone");
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(model.getAttribute("zone")).isInstanceOfSatisfying(ZoneViews.ZonePage.class,
                page -> assertThat(page.owner()).isEqualTo(ZonesController.UNKNOWN_OWNER));
        assertThat(counts.counted().stream().map(ObserverCount::name))
                .anyMatch(name -> name != null && name.contains("ownerHandleLookup"));
    }

    @Test
    void list_whenTheZoneReadFails_showsNoZones_andCountsIt() {
        ZonesController controller = new ZonesController(zonesDown(), ZonesControllerTestConfig.ZONES.zoneCommand(),
                ZonesControllerTestConfig.NATURALISTS.naturalistQuery(), ZonesControllerTestConfig.IMAGE_STORE);
        ConcurrentModel model = new ConcurrentModel();

        String view = controller.list(patrick(), model);

        assertThat(view).isEqualTo("zone/list");
        assertThat(model.getAttribute("page")).isInstanceOfSatisfying(ZoneViews.ListPage.class, page -> {
            assertThat(page.yours()).isEmpty();
            assertThat(page.shared()).isEmpty();
        });
        assertThat(counts.counted().stream().map(ObserverCount::name))
                .anyMatch(name -> name != null && name.contains("zoneList"));
    }
}
