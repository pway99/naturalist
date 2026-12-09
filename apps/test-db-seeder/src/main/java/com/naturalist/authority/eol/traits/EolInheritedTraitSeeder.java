package com.naturalist.authority.eol.traits;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.List;

/** Seeds TraitBank inherited-record links through the real RDBMS adapter (split-package with the rdbms module). */
public final class EolInheritedTraitSeeder {

    private EolInheritedTraitSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<EolInheritedTrait> entities = database.getNamed(EolInheritedTraitTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, EolInheritedTraitMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            EolInheritedTraitEntityRepositoryRdbms repo = new EolInheritedTraitEntityRepositoryRdbms(session.getMapper(EolInheritedTraitMapper.class));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
