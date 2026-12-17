package com.naturalist.ecology.journal;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;

/**
 * Seeds the ecology journal through the real RDBMS adapters (split-package with the rdbms and repository-test
 * modules): the sightings and stakeouts first, then the photos, the stakeouts' finds and the stories, which hold
 * keys to them. Participant references go through the in-memory codec, which knows the insects and plants the
 * fixtures name.
 */
public final class EcologyCatalogueSeeder {

    private EcologyCatalogueSeeder() {
    }

    public static void seed(DataSource dataSource, NaturalistDatabase database) {
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(dataSource,
                EcologySightingMapper.class, EcologyStakeoutInfoMapper.class, EcologyStakeoutFindMapper.class,
                EcologySightingPhotoMapper.class, EcologyStoryMapper.class, EcologyPendingIdentificationMapper.class);
        try (SqlSession session = factory.openSession(false)) {
            ParticipantRefCodec codec = new EcologyParticipantRefCodecMock();
            EcologySightingMapper sightingMapper = session.getMapper(EcologySightingMapper.class);
            EcologyStoryMapper storyMapper = session.getMapper(EcologyStoryMapper.class);
            EcologySightingEntityRepositoryRdbms sightings = new EcologySightingEntityRepositoryRdbms(
                    sightingMapper, new EcologySightingTransaction(sightingMapper, codec), codec);
            EcologyStakeoutInfoEntityRepositoryRdbms stakeouts = new EcologyStakeoutInfoEntityRepositoryRdbms(
                    session.getMapper(EcologyStakeoutInfoMapper.class), codec);
            EcologyStakeoutFindEntityRepositoryRdbms finds = new EcologyStakeoutFindEntityRepositoryRdbms(
                    session.getMapper(EcologyStakeoutFindMapper.class), codec);
            EcologySightingPhotoMapper photoMapper = session.getMapper(EcologySightingPhotoMapper.class);
            EcologySightingPhotoEntityRepositoryRdbms photos = new EcologySightingPhotoEntityRepositoryRdbms(
                    photoMapper, new EcologySightingPhotoTransaction(photoMapper, codec), codec);
            EcologyStoryEntityRepositoryRdbms stories = new EcologyStoryEntityRepositoryRdbms(
                    storyMapper, new EcologyStoryTransaction(storyMapper));
            database.getNamed(EcologySightingTestEntitySource.class).entityStream().forEach(sightings::insert);
            database.getNamed(EcologyStakeoutInfoTestEntitySource.class).entityStream().forEach(stakeouts::insert);
            database.getNamed(EcologySightingPhotoTestEntitySource.class).entityStream().forEach(photos::insert);
            database.getNamed(EcologyStakeoutFindTestEntitySource.class).entityStream().forEach(finds::insert);
            database.getNamed(EcologyStoryTestEntitySource.class).entityStream().forEach(stories::insert);
            EcologyPendingIdentificationEntityRepositoryRdbms pendingIdentifications =
                    new EcologyPendingIdentificationEntityRepositoryRdbms(
                            session.getMapper(EcologyPendingIdentificationMapper.class), codec);
            database.getNamed(EcologyPendingIdentificationTestEntitySource.class).entityStream()
                    .forEach(pendingIdentifications::insert);
            session.commit();
        }
    }
}
