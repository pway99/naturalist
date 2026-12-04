package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import static org.assertj.core.api.Assertions.assertThat;

class InsectViewFactoryTest {
    private static final NaturalistName FLORA = NaturalistName.of("flora-mendez");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectQuery insectQuery;

    InsectRankName species = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;

    /** The viewer's "collected" lookup failing (the araneae BadSqlGrammarException) leaves the biology standing. */
    @Test
    void buildRankPage_viewerLookupFails_answersTheBiologyAndAnUnansweredViewer() {
        InsectViews.RankPage page = new InsectViewFactory(withFailingViewerLookup(insectQuery))
                .buildRankPage(species, FLORA).orElseThrow();

        assertThat(page.insect()).isEqualTo(insectQuery.getByName(species).orElseThrow());
        assertThat(page.viewer()).isEqualTo(InsectViews.Viewer.unanswered());
    }

    private static InsectQuery withFailingViewerLookup(InsectQuery real) {
        InsectQuery.ObservationQuery observations = proxy(InsectQuery.ObservationQuery.class, (p, method, args) -> {
            if (method.getName().equals("forNaturalistAndSubjects")) {
                throw new IllegalStateException("the observation table cannot be read");
            }
            return invoke(method, real.observations(), args);
        });
        return proxy(InsectQuery.class, (p, method, args) ->
                method.getName().equals("observations") ? observations : invoke(method, real, args));
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static Object invoke(Method method, Object target, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
