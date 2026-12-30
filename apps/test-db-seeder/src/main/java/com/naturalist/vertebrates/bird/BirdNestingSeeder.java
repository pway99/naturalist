package com.naturalist.vertebrates.bird;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import java.util.List;
import javax.sql.DataSource;

/** Seeds {@link BirdNesting} facts through the real RDBMS adapter (split package with the rdbms module). */
public final class BirdNestingSeeder {

    private BirdNestingSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<BirdNesting> facts = database.getNamed(BirdNestingTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, BirdNestingMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            BirdNestingEntityRepositoryRdbms repository = new BirdNestingEntityRepositoryRdbms(session.getMapper(BirdNestingMapper.class));
            facts.forEach(repository::insert);
            session.commit();
        }
    }
}
