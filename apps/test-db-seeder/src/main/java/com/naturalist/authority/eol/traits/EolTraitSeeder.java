package com.naturalist.authority.eol.traits;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.List;

/** Seeds TraitBank trait records through the real RDBMS adapter (split-package with the rdbms module). */
public final class EolTraitSeeder {

    private EolTraitSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<EolTrait> entities = database.getNamed(EolTraitTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, EolTraitMapper.class, EolTraitTextMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            EolTraitEntityRepositoryRdbms repo = new EolTraitEntityRepositoryRdbms(session.getMapper(EolTraitMapper.class),
                    session.getMapper(EolTraitTextMapper.class));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
