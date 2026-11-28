package com.naturalist.account;

import com.naturalist.observability.Observer;
import com.naturalist.persistence.MyBatisSupport;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;

import javax.sql.DataSource;
import java.util.Collection;

/** Public seed entrypoint: replays already-loaded accounts + verification tokens through this
 *  module's rdbms adapters' insert(), FK-ordered (accounts before tokens), committing once.
 *  Callers (the seeder app) load the JSON-backed TestEntitySources and pass the entities in —
 *  this module never depends on the test-fixture module itself. */
public final class AccountRdbmsSeed {

    private static final Observer observer = Observer.forClass(AccountRdbmsSeed.class);

    private AccountRdbmsSeed() {
    }

    public static void seed(DataSource dataSource,
                            Collection<Account> accounts,
                            Collection<EmailVerificationToken> tokens) {
        observer.arguments("seed", i -> i
                .notNull(dataSource, "dataSource")
                .observableCollection(accounts, "accounts")
                .observableCollection(tokens, "tokens"))
                .throwWhenInvalid();
        SqlSessionFactory factory = MyBatisSupport.sessionFactory(
                dataSource, AccountMapper.class, EmailVerificationTokenMapper.class);

        try (SqlSession session = factory.openSession(false)) {
            AccountEntityRepositoryRdbms accountRepo = new AccountEntityRepositoryRdbms(session.getMapper(AccountMapper.class));
            accounts.forEach(accountRepo::insert);

            EmailVerificationTokenRepositoryRdbms tokenRepo = new EmailVerificationTokenRepositoryRdbms(session.getMapper(EmailVerificationTokenMapper.class));
            tokens.forEach(tokenRepo::insert);

            session.commit();
        }
    }
}
