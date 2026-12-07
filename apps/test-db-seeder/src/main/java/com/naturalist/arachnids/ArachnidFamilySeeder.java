package com.naturalist.arachnids;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

import java.util.List;

/** Seeds arachnid families through the real RDBMS adapter (split-package with the rdbms module). */
public final class ArachnidFamilySeeder {

    private ArachnidFamilySeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<ArachnidFamily> entities = database.getNamed(ArachnidFamilyTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, ArachnidFamilyMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ArachnidFamilyEntityRepositoryRdbms repo = new ArachnidFamilyEntityRepositoryRdbms(session.getMapper(ArachnidFamilyMapper.class),
                    new ArachnidFamilyTransaction(session.getMapper(ArachnidFamilyMapper.class)));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
