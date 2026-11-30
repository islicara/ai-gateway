package com.aigateway.controlplane.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "plan")
public class Plan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(name = "requests_per_minute", nullable = false)
    private int requestsPerMinute;

    @Column(nullable = false)
    private int burst;

    protected Plan() {}

    public Long getId() { return id; }
    public String getName() { return name; }
    public int getRequestsPerMinute() { return requestsPerMinute; }
    public int getBurst() { return burst; }
}
