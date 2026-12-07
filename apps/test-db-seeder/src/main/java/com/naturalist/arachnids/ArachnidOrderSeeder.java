package com.naturalist.arachnids;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

import java.util.List;

/** Seeds arachnid orders through the real RDBMS adapter (split-package with the rdbms module). */
public final class ArachnidOrderSeeder {

    private ArachnidOrderSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<ArachnidOrder> entities = database.getNamed(ArachnidOrderTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, ArachnidOrderMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ArachnidOrderEntityRepositoryRdbms repo = new ArachnidOrderEntityRepositoryRdbms(session.getMapper(ArachnidOrderMapper.class),
                    new ArachnidOrderTransaction(session.getMapper(ArachnidOrderMapper.class)));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
