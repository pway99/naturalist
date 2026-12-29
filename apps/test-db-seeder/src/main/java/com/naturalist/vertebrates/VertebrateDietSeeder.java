package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import java.util.List;
import javax.sql.DataSource;

/** Seeds {@link VertebrateDiet} facts through the real RDBMS adapter (split package with the rdbms module). */
public final class VertebrateDietSeeder {

    private VertebrateDietSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<VertebrateDiet> facts = database.getNamed(VertebrateDietTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, VertebrateDietMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            VertebrateDietEntityRepositoryRdbms repository = new VertebrateDietEntityRepositoryRdbms(session.getMapper(VertebrateDietMapper.class),
                    new VertebrateDietTransaction(session.getMapper(VertebrateDietMapper.class)));
            facts.forEach(repository::insert);
            session.commit();
        }
    }
}
