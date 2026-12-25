package com.naturalist.library;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.List;

/** Seeds the {@link ReferenceSite}s; they refer to no other table. */
public final class ReferenceSiteSeeder {

    private ReferenceSiteSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<ReferenceSite> sites = database.getNamed(ReferenceSiteTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, ReferenceSiteMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ReferenceSiteEntityRepositoryRdbms repo =
                    new ReferenceSiteEntityRepositoryRdbms(session.getMapper(ReferenceSiteMapper.class));
            sites.forEach(repo::insert);
            session.commit();
        }
    }
}
