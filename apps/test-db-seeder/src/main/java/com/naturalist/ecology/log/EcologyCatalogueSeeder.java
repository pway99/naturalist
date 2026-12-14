package com.naturalist.ecology.log;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

/**
 * Seeds the ecology log through the real RDBMS adapters (split-package with the rdbms and repository-test
 * modules): the sightings and watches first, then the photos and stories, which hold keys to them. Participant
 * references go through the in-memory codec, which knows the insects and plants the fixtures name.
 */
public final class EcologyCatalogueSeeder {

    private EcologyCatalogueSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource,
                EcologySightingMapper.class, EcologyWatchMapper.class, EcologySightingPhotoMapper.class,
                EcologyStoryMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ParticipantRefCodec codec = new EcologyParticipantRefCodecMock();
            EcologySightingMapper sightingMapper = session.getMapper(EcologySightingMapper.class);
            EcologyWatchMapper watchMapper = session.getMapper(EcologyWatchMapper.class);
            EcologyStoryMapper storyMapper = session.getMapper(EcologyStoryMapper.class);
            EcologySightingEntityRepositoryRdbms sightings = new EcologySightingEntityRepositoryRdbms(
                    sightingMapper, new EcologySightingTransaction(sightingMapper, codec), codec);
            EcologyWatchEntityRepositoryRdbms watches = new EcologyWatchEntityRepositoryRdbms(
                    watchMapper, new EcologyWatchTransaction(watchMapper, codec), codec);
            EcologySightingPhotoEntityRepositoryRdbms photos = new EcologySightingPhotoEntityRepositoryRdbms(
                    session.getMapper(EcologySightingPhotoMapper.class));
            EcologyStoryEntityRepositoryRdbms stories = new EcologyStoryEntityRepositoryRdbms(
                    storyMapper, new EcologyStoryTransaction(storyMapper));
            database.getNamed(EcologySightingTestEntitySource.class).entityStream().forEach(sightings::insert);
            database.getNamed(EcologyWatchTestEntitySource.class).entityStream().forEach(watches::insert);
            database.getNamed(EcologySightingPhotoTestEntitySource.class).entityStream().forEach(photos::insert);
            database.getNamed(EcologyStoryTestEntitySource.class).entityStream().forEach(stories::insert);
            session.commit();
        }
    }
}
