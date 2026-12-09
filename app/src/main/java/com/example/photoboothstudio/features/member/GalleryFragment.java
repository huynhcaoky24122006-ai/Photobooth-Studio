package com.example.photoboothstudio.features.member;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.photoboothstudio.R;
import com.example.photoboothstudio.data.remote.FirebaseAuthHelper;
import com.example.photoboothstudio.data.repository.PhotoRepository;
import com.example.photoboothstudio.models.Photo;

import java.util.List;

public class GalleryFragment extends Fragment {

    private static final int SPAN_COUNT = 3;

    private RecyclerView rvPhotos;
    private ProgressBar progressLoading;
    private TextView tvMessage;

    private GalleryAdapter adapter;
    private PhotoRepository photoRepository;
    private boolean syncCompleted;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_gallery, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        photoRepository = PhotoRepository.getInstance(requireContext());

        rvPhotos = view.findViewById(R.id.rvPhotos);
        progressLoading = view.findViewById(R.id.progressLoading);
        tvMessage = view.findViewById(R.id.tvMessage);

        adapter = new GalleryAdapter(this::onPhotoClicked);
        rvPhotos.setLayoutManager(new GridLayoutManager(requireContext(), SPAN_COUNT));
        rvPhotos.setAdapter(adapter);
    }

    @Override
    public void onResume() {
        super.onResume();
        loadPhotos();
    }

    private void loadPhotos() {
        if (!FirebaseAuthHelper.getInstance().isSignedIn()) {
            showMessage("Vui lòng đăng nhập để xem Kho Ảnh.");
            return;
        }

        syncCompleted = false;
        if (adapter.getItemCount() == 0) {
            showLoading();
        }

        photoRepository.getCachedPhotos(new PhotoRepository.RepoCallback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> cached) {
                if (!isAdded() || syncCompleted || cached.isEmpty()) {
                    return;
                }
                adapter.setPhotos(cached);
                showList();
            }

            @Override
            public void onError(@NonNull String message) {
            }
        });

        photoRepository.syncPhotos(new PhotoRepository.RepoCallback<List<Photo>>() {
            @Override
            public void onSuccess(List<Photo> photos) {
                if (!isAdded()) {
                    return;
                }
                syncCompleted = true;
                adapter.setPhotos(photos);
                if (photos.isEmpty()) {
                    showMessage("Kho Ảnh đang trống.\nHãy chụp ảnh và bấm Lưu ảnh để thêm vào đây.");
                } else {
                    showList();
                }
            }

            @Override
            public void onError(@NonNull String message) {
                if (!isAdded()) {
                    return;
                }
                if (adapter.getItemCount() == 0) {
                    showMessage(message);
                } else {
                    if (getContext() != null) {
                        Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });
    }

    private void onPhotoClicked(@NonNull Photo photo) {
        if (!isAdded() || getContext() == null) return;
        Intent intent = new Intent(getContext(), PhotoDetailActivity.class);
        intent.putExtra(PhotoDetailActivity.EXTRA_PHOTO, photo);
        startActivity(intent);
    }

    private void showLoading() {
        progressLoading.setVisibility(View.VISIBLE);
        tvMessage.setVisibility(View.GONE);
    }

    private void showList() {
        progressLoading.setVisibility(View.GONE);
        tvMessage.setVisibility(View.GONE);
        rvPhotos.setVisibility(View.VISIBLE);
    }

    private void showMessage(String message) {
        progressLoading.setVisibility(View.GONE);
        rvPhotos.setVisibility(View.GONE);
        tvMessage.setText(message);
        tvMessage.setVisibility(View.VISIBLE);
    }
}
