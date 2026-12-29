package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

import java.util.List;

/** Seeds vertebrate families through the real RDBMS adapter (split-package with the rdbms module). */
public final class VertebrateFamilySeeder {

    private VertebrateFamilySeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<VertebrateFamily> entities = database.getNamed(VertebrateFamilyTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, VertebrateFamilyMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            VertebrateFamilyEntityRepositoryRdbms repo = new VertebrateFamilyEntityRepositoryRdbms(session.getMapper(VertebrateFamilyMapper.class),
                    new VertebrateFamilyTransaction(session.getMapper(VertebrateFamilyMapper.class)));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
