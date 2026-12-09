package com.naturalist.authority.eol.traits;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.List;

/** Seeds the TraitBank release record through the real RDBMS adapter (split-package with the rdbms module). */
public final class EolTraitReleaseSeeder {

    private EolTraitReleaseSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<EolTraitRelease> entities = database.getNamed(EolTraitReleaseTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, EolTraitReleaseMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            EolTraitReleaseEntityRepositoryRdbms repo = new EolTraitReleaseEntityRepositoryRdbms(session.getMapper(EolTraitReleaseMapper.class));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
