package logistica.juncan.organizations;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByCognitoSub(String cognitoSub);

    /** Alta idempotente: si dos peticiones del mismo usuario llegan a la vez, solo una inserta. */
    @Modifying
    @Query(value = """
            insert into users (cognito_sub, email, full_name)
            values (:sub, :email, :fullName)
            on conflict (cognito_sub) do nothing
            """, nativeQuery = true)
    void insertIfAbsent(@Param("sub") String sub, @Param("email") String email, @Param("fullName") String fullName);
}
