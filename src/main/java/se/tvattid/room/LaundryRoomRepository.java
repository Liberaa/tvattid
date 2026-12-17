package se.tvattid.room;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LaundryRoomRepository extends JpaRepository<LaundryRoom, Long> {

    List<LaundryRoom> findAllByOrderByIdAsc();
}
