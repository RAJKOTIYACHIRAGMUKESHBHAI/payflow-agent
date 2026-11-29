package com.payflow.service.impl;

import com.payflow.dto.request.ClientRequest;
import com.payflow.dto.response.ClientResponse;
import com.payflow.entity.Client;
import com.payflow.repository.ClientRepository;
import com.payflow.service.ClientService;
import com.payflow.service.CurrentUserService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class ClientServiceImpl implements ClientService {

    private final ClientRepository clientRepository;
    private final CurrentUserService currentUserService;

    public ClientServiceImpl(ClientRepository clientRepository, CurrentUserService currentUserService) {
        this.clientRepository = clientRepository;
        this.currentUserService = currentUserService;
    }

    @Override
    public ClientResponse createClient(ClientRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        Optional<Client> existing = clientRepository.findByEmailAndUserId(request.getEmail(), userId);
        if (existing.isPresent()) {
            return mapToResponse(existing.get());
        }

        Client client = new Client();
        client.setName(request.getName());
        client.setEmail(request.getEmail());
        client.setPhone(request.getPhone());
        client.setAddress(request.getAddress());
        client.setUserId(userId);

        Client saved = clientRepository.save(client);
        return mapToResponse(saved);
    }

    @Override
    public List<ClientResponse> getAllClients() {
        Long userId = currentUserService.requireCurrentUserId();
        return clientRepository.findAllByUserId(userId).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public ClientResponse getClientById(Long id) {
        Long userId = currentUserService.requireCurrentUserId();
        Client client = clientRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new RuntimeException("Client not found with id: " + id));
        return mapToResponse(client);
    }

    @Override
    public ClientResponse updateClient(Long id, ClientRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        Client client = clientRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new RuntimeException("Client not found with id: " + id));

        Optional<Client> existingByEmail = clientRepository.findByEmailAndUserId(request.getEmail(), userId);
        if (existingByEmail.isPresent() && !existingByEmail.get().getId().equals(id)) {
            throw new RuntimeException("Client email already exists");
        }
        client.setName(request.getName());
        client.setEmail(request.getEmail());
        client.setPhone(request.getPhone());
        client.setAddress(request.getAddress());
        client.setUserId(userId);

        Client updated = clientRepository.save(client);
        return mapToResponse(updated);
    }

    @Override
    public void deleteClient(Long id) {
        Long userId = currentUserService.requireCurrentUserId();
        Client client = clientRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new RuntimeException("Client not found with id: " + id));
        clientRepository.delete(client);
    }

    private ClientResponse mapToResponse(Client client) {
        return new ClientResponse(
                client.getId(),
                client.getName(),
                client.getEmail(),
                client.getPhone(),
                client.getAddress()
        );
    }
}
