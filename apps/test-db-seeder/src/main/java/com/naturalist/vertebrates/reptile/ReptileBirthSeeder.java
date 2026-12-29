package com.naturalist.vertebrates.reptile;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import java.util.List;
import javax.sql.DataSource;

/** Seeds {@link ReptileBirth} facts through the real RDBMS adapter (split package with the rdbms module). */
public final class ReptileBirthSeeder {

    private ReptileBirthSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<ReptileBirth> facts = database.getNamed(ReptileBirthTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, ReptileBirthMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ReptileBirthEntityRepositoryRdbms repository = new ReptileBirthEntityRepositoryRdbms(session.getMapper(ReptileBirthMapper.class));
            facts.forEach(repository::insert);
            session.commit();
        }
    }
}
