package com.naturalist.vertebrates.reptile;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import java.util.List;
import javax.sql.DataSource;

/** Seeds {@link ReptileVenom} facts through the real RDBMS adapter (split package with the rdbms module). */
public final class ReptileVenomSeeder {

    private ReptileVenomSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<ReptileVenom> facts = database.getNamed(ReptileVenomTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, ReptileVenomMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ReptileVenomEntityRepositoryRdbms repository = new ReptileVenomEntityRepositoryRdbms(session.getMapper(ReptileVenomMapper.class));
            facts.forEach(repository::insert);
            session.commit();
        }
    }
}
