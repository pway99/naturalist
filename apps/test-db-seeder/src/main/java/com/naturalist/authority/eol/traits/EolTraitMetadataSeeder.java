package com.naturalist.authority.eol.traits;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.List;

/** Seeds TraitBank metadata records through the real RDBMS adapter (split-package with the rdbms module). */
public final class EolTraitMetadataSeeder {

    private EolTraitMetadataSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        List<EolTraitMetadata> entities = database.getNamed(EolTraitMetadataTestEntitySource.class).entityStream().toList();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource, EolTraitMetadataMapper.class, EolTraitTextMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            EolTraitMetadataEntityRepositoryRdbms repo = new EolTraitMetadataEntityRepositoryRdbms(session.getMapper(EolTraitMetadataMapper.class),
                    session.getMapper(EolTraitTextMapper.class));
            entities.forEach(repo::insert);
            session.commit();
        }
    }
}
