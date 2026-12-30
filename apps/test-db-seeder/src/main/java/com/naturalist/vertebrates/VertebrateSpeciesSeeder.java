package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

import java.util.List;

/** Seeds vertebrate species through the real RDBMS adapter (split-package with the rdbms module). */
public final class VertebrateSpeciesSeeder {

    private VertebrateSpeciesSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<VertebrateSpecies> entities = database.getNamed(VertebrateSpeciesTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, VertebrateSpeciesMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            VertebrateSpeciesEntityRepositoryRdbms repo = new VertebrateSpeciesEntityRepositoryRdbms(session.getMapper(VertebrateSpeciesMapper.class),
                    new VertebrateSpeciesTransaction(session.getMapper(VertebrateSpeciesMapper.class)));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
