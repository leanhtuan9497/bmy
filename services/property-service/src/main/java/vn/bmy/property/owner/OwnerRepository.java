package vn.bmy.property.owner;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;


public interface OwnerRepository extends JpaRepository<Owner, UUID> {

    List<Owner> findTop200ByOrderByNameAsc();

    List<Owner> findTop200ByActiveOrderByNameAsc(boolean active);

}
