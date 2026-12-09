package com.naturalist.clades;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

/**
 * Seeds the curated {@link CladeInfo}s (with their lower boundaries) and then their {@link CladeReference}s, which
 * carry a within-clades {@code clade_id} FK. Lives in the domain's package (split-package with the rdbms module) so it
 * reaches the package-private adapters, mappers and test-entity-sources directly.
 */
public final class CladeSeeder {

    private CladeSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, CladeInfoMapper.class,
                CladeReferenceMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            CladeInfoMapper infoMapper = session.getMapper(CladeInfoMapper.class);
            CladeInfoEntityRepositoryRdbms infos =
                    new CladeInfoEntityRepositoryRdbms(infoMapper, new CladeInfoTransaction(infoMapper));
            CladeReferenceEntityRepositoryRdbms references =
                    new CladeReferenceEntityRepositoryRdbms(session.getMapper(CladeReferenceMapper.class));
            database.getNamed(CladeInfoTestEntitySource.class).entityStream().forEach(infos::insert);
            database.getNamed(CladeReferenceTestEntitySource.class).entityStream().forEach(references::insert);
            session.commit();
        }
    }
}
