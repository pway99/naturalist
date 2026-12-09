package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Seeds EOL hierarchy taxa through the real RDBMS adapter (split-package with the rdbms module), root first. */
public final class EolTaxonSeeder {

    private EolTaxonSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<EolTaxon> rootFirst = rootFirst(database.getNamed(EolTaxonTestEntitySource.class).entityStream().toList());
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, EolTaxonMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            EolTaxonEntityRepositoryRdbms repo = new EolTaxonEntityRepositoryRdbms(session.getMapper(EolTaxonMapper.class));
            rootFirst.forEach(repo::insert);
            session.commit();
        }
    }

    /** The taxa ordered by depth in their own parent chain, so every parent is inserted before its children. */
    static List<EolTaxon> rootFirst(List<EolTaxon> taxa) {
        Map<EolTaxonName, EolTaxon> byName = new HashMap<>();
        taxa.forEach(taxon -> byName.put(taxon.name(), taxon));
        Map<EolTaxonName, Integer> depths = new HashMap<>();
        List<EolTaxon> ordered = new ArrayList<>(taxa);
        ordered.sort((a, b) -> Integer.compare(depthOf(a, byName, depths), depthOf(b, byName, depths)));
        return ordered;
    }

    private static int depthOf(EolTaxon taxon, Map<EolTaxonName, EolTaxon> byName, Map<EolTaxonName, Integer> depths) {
        Integer known = depths.get(taxon.name());
        if (known != null) return known;
        int depth = 0;
        EolTaxon current = taxon;
        while (current.parent() != null && byName.containsKey(current.parent()) && depth <= byName.size()) {
            current = byName.get(current.parent());
            depth++;
        }
        depths.put(taxon.name(), depth);
        return depth;
    }
}
