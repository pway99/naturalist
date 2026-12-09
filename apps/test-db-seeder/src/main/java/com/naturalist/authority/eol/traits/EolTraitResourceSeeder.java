package com.naturalist.authority.eol.traits;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.List;

/** Seeds TraitBank resources through the real RDBMS adapter (split-package with the rdbms module). */
public final class EolTraitResourceSeeder {

    private EolTraitResourceSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<EolResource> entities = database.getNamed(EolTraitResourceTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, EolTraitResourceMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            EolTraitResourceEntityRepositoryRdbms repo = new EolTraitResourceEntityRepositoryRdbms(session.getMapper(EolTraitResourceMapper.class));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
