package com.naturalist.arachnids;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

import java.util.List;

/** Seeds arachnid species through the real RDBMS adapter (split-package with the rdbms module). */
public final class ArachnidSpeciesSeeder {

    private ArachnidSpeciesSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<ArachnidSpecies> entities = database.getNamed(ArachnidSpeciesTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, ArachnidSpeciesMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ArachnidSpeciesEntityRepositoryRdbms repo = new ArachnidSpeciesEntityRepositoryRdbms(session.getMapper(ArachnidSpeciesMapper.class),
                    new ArachnidSpeciesTransaction(session.getMapper(ArachnidSpeciesMapper.class)));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
