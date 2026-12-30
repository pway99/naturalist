package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

import java.util.List;

/** Seeds vertebrate genera through the real RDBMS adapter (split-package with the rdbms module). */
public final class VertebrateGenusSeeder {

    private VertebrateGenusSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<VertebrateGenus> entities = database.getNamed(VertebrateGenusTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, VertebrateGenusMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            VertebrateGenusEntityRepositoryRdbms repo = new VertebrateGenusEntityRepositoryRdbms(session.getMapper(VertebrateGenusMapper.class),
                    new VertebrateGenusTransaction(session.getMapper(VertebrateGenusMapper.class)));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
