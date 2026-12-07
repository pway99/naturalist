package com.naturalist.arachnids;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

import java.util.List;

/** Seeds arachnid genera through the real RDBMS adapter (split-package with the rdbms module). */
public final class ArachnidGenusSeeder {

    private ArachnidGenusSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<ArachnidGenus> entities = database.getNamed(ArachnidGenusTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, ArachnidGenusMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ArachnidGenusEntityRepositoryRdbms repo = new ArachnidGenusEntityRepositoryRdbms(session.getMapper(ArachnidGenusMapper.class),
                    new ArachnidGenusTransaction(session.getMapper(ArachnidGenusMapper.class)));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
