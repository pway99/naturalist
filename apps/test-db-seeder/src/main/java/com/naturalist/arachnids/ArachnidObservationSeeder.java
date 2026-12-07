package com.naturalist.arachnids;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

import java.util.List;

/** Seeds arachnid observations through the real RDBMS adapter (split-package with the rdbms module). */
public final class ArachnidObservationSeeder {

    private ArachnidObservationSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<OrganismObservation<ArachnidObservationId, ArachnidRankName>> entities = database.getNamed(ArachnidObservationTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, ArachnidObservationMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ArachnidObservationEntityRepositoryRdbms repo = new ArachnidObservationEntityRepositoryRdbms(session.getMapper(ArachnidObservationMapper.class),
                    new ArachnidObservationTransaction(session.getMapper(ArachnidObservationMapper.class)));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
