package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

import java.util.List;

/** Seeds vertebrate orders through the real RDBMS adapter (split-package with the rdbms module). */
public final class VertebrateOrderSeeder {

    private VertebrateOrderSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<VertebrateOrder> entities = database.getNamed(VertebrateOrderTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, VertebrateOrderMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            VertebrateOrderEntityRepositoryRdbms repo = new VertebrateOrderEntityRepositoryRdbms(session.getMapper(VertebrateOrderMapper.class),
                    new VertebrateOrderTransaction(session.getMapper(VertebrateOrderMapper.class)));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
