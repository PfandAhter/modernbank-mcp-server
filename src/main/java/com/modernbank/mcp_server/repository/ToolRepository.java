package com.modernbank.mcp_server.repository;

import com.modernbank.mcp_server.entity.ToolEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ToolRepository extends JpaRepository<ToolEntity, String> {
    Optional<ToolEntity> findByName(String name);
    List<ToolEntity> findByEnabledTrue();
    boolean existsByName(String name);
}