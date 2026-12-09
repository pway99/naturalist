package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.List;

/** Seeds EOL hierarchy synonyms through the real RDBMS adapter (split-package with the rdbms module). */
public final class EolSynonymSeeder {

    private EolSynonymSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<EolSynonym> entities = database.getNamed(EolSynonymTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, EolSynonymMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            EolSynonymEntityRepositoryRdbms repo = new EolSynonymEntityRepositoryRdbms(session.getMapper(EolSynonymMapper.class));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
