package com.aigateway.controlplane.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "client")
public class Client {

    public enum Status { ACTIVE, SUSPENDED }

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @ManyToOne(optional = false)
    @JoinColumn(name = "plan_id")
    private Plan plan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected Client() {}

    public Client(UUID id, String name, Plan plan) {
        this.id = id;
        this.name = name;
        this.plan = plan;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public Plan getPlan() { return plan; }
    public Status getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }

    public void suspend() { this.status = Status.SUSPENDED; }
    public void activate() { this.status = Status.ACTIVE; }
}
