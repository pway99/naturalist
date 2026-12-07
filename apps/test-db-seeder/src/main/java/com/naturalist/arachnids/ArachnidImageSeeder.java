package com.naturalist.arachnids;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observation.OrganismImage;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

import java.util.List;

/** Seeds arachnid images through the real RDBMS adapter (split-package with the rdbms module). */
public final class ArachnidImageSeeder {

    private ArachnidImageSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> entities = database.getNamed(ArachnidImageTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, ArachnidImageMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ArachnidImageEntityRepositoryRdbms repo = new ArachnidImageEntityRepositoryRdbms(session.getMapper(ArachnidImageMapper.class));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
