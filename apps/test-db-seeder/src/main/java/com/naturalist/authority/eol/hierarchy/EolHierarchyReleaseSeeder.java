package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.List;

/** Seeds the EOL hierarchy release record through the real RDBMS adapter (split-package with the rdbms module). */
public final class EolHierarchyReleaseSeeder {

    private EolHierarchyReleaseSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<EolHierarchyRelease> entities =
                database.getNamed(EolHierarchyReleaseTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, EolHierarchyReleaseMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            EolHierarchyReleaseEntityRepositoryRdbms repo =
                    new EolHierarchyReleaseEntityRepositoryRdbms(session.getMapper(EolHierarchyReleaseMapper.class));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
