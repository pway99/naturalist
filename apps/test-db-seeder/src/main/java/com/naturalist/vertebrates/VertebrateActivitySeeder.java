package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import java.util.List;
import javax.sql.DataSource;

/** Seeds {@link VertebrateActivity} facts through the real RDBMS adapter (split package with the rdbms module). */
public final class VertebrateActivitySeeder {

    private VertebrateActivitySeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<VertebrateActivity> facts = database.getNamed(VertebrateActivityTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, VertebrateActivityMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            VertebrateActivityEntityRepositoryRdbms repository = new VertebrateActivityEntityRepositoryRdbms(session.getMapper(VertebrateActivityMapper.class),
                    new VertebrateActivityTransaction(session.getMapper(VertebrateActivityMapper.class)));
            facts.forEach(repository::insert);
            session.commit();
        }
    }
}
