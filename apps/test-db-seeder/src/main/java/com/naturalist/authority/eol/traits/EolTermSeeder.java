package com.naturalist.authority.eol.traits;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Seeds TraitBank terms through the real RDBMS adapter (split-package with the rdbms module), parents first, since the
 * adapter links a term only to parents already written.
 */
public final class EolTermSeeder {

    private EolTermSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<EolTerm> parentsFirst = parentsFirst(database.getNamed(EolTermTestEntitySource.class).entityStream().toList());
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, EolTermMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            EolTermEntityRepositoryRdbms repo = new EolTermEntityRepositoryRdbms(session.getMapper(EolTermMapper.class));
            parentsFirst.forEach(repo::insert);
            session.commit();
        }
    }

    /**
     * The terms ordered so every parent the list holds comes before its children. A parent the list does not hold is
     * left for the adapter to refuse; a cycle keeps its terms in list order and fails there too.
     */
    static List<EolTerm> parentsFirst(List<EolTerm> terms) {
        Map<EolTermUri, EolTerm> byUri = new LinkedHashMap<>();
        terms.forEach(term -> byUri.put(term.uri(), term));
        Set<EolTermUri> placed = new LinkedHashSet<>();
        List<EolTerm> ordered = new ArrayList<>();
        terms.forEach(term -> place(term, byUri, placed, new LinkedHashSet<>(), ordered));
        return ordered;
    }

    private static void place(EolTerm term, Map<EolTermUri, EolTerm> byUri, Set<EolTermUri> placed,
                              Set<EolTermUri> visiting, List<EolTerm> ordered) {
        if (placed.contains(term.uri()) || !visiting.add(term.uri())) return;
        term.parents().stream().map(byUri::get).filter(parent -> parent != null)
                .forEach(parent -> place(parent, byUri, placed, visiting, ordered));
        placed.add(term.uri());
        ordered.add(term);
    }
}
