# Haula 4.2.0 · Pelacakan 82 penyempurnaan

[Ringkasan rilis](haula-4.2.0.md) · [Pengujian](../../VERIFIKASI.md) · [Riset dan lisensi](riset-4.2.0.md) · [Petunjuk pemakaian](../../PANDUAN.md)

Spesifikasi memuat rentang kode dan jumlah per kelompok, disertai rincian perilaku. Nama setiap baris di bawah merupakan pemetaan rincian tersebut. Urutan ini khusus rilis 4.2.0. Kode lama dalam **Cari fitur** tetap berlaku. Perilaku otomatis seperti penggunaan ulang ubin tidak mendapat pintasan baru.

Kolom **Status** mencatat penerapan dalam kode dan batas pengujiannya. Kolom **Uji PC** menyebut satu pengujian terkait yang lulus dalam rangkaian komputer. Beberapa pengujian memeriksa satu komponen dari pengalaman yang lebih luas. Jumlah baris berbeda dari jumlah pengujian. Hasil kamera, kontras layar, sensor, daya dan waktu gambar di Motorola belum diukur. Nama berkas mengarah ke [paket Kotlin Haula](../../app/src/main/java/id/haula/trail). Uji berada di [unit](../../app/src/test/java/id/haula/trail), [antarmuka](../../app/src/hostUi/java/id/haula/trail) dan [data nasional](../../app/src/fullMapTest/java/id/haula/trail).

## Peta 2D · 15

| Kode | Hasil yang dapat diperiksa | Implementasi | Uji PC | Status |
|---|---|---|---|---|
| M01 | Pulihkan kamera utama setelah aplikasi ditutup. Validasi pusat, sudut dan zoom. | `MapCamera.kt` `MapUI.kt` | `LocalDataTest.coldViewportPersistsOnlyTheCameraAndIgnoresLateCallbacksAfterRestore` | Diterapkan |
| M02 | Buka peta saat GPS masih mencari. Penjelajahan manual membatalkan pemusatan otomatis. | `MapUI.kt` `LocationSearch.kt` | `TrailScreenTest.gpsOnMainMapCentersCachedFixKeepsReceiverOnPanAndRestoresAfterSignalLoss` | Diterapkan |
| M03 | Tutup sisi yang tersingkap saat rotasi dan perubahan skala dengan bagian peta yang sesuai koordinat. | `MapEngine.kt` `TileBackdrop.kt` | `TrailScreenTest.rapidPansReversalsAndTwistsKeepARealMapInTheViewport` | Diterapkan |
| M04 | Gunakan ulang ubin induk, anak dan cucu, termasuk ukuran ganjil. Pengganti tetap menunggu detail asli. | `TileBackdrop.kt` `MapEngine.kt` | `MapDetailsTest.zoomOutReusesAllQuadrantsWithoutMaskingNativeJobsOrRetainingOverlays` | Diterapkan |
| M05 | Siapkan area di depan gerakan, kamera, GPS atau GPX setelah area layar siap. Batasi pekerjaan tambahan. | `MapEngine.kt` | `TrailScreenTest.rapidPansReversalsAndTwistsKeepARealMapInTheViewport` | Diterapkan · Cakupan gambar diperiksa. Penghematan latensi perlu perangkat. |
| M06 | Jaga sekeliling layar dalam RAM dan lepaskan referensi ketika ruang menipis. | `MapEngine.kt` `TileBackdrop.kt` | `MapDetailsTest.backdropReturnsReferencesWhenHeapPressureRises` | Diterapkan |
| M07 | Gabungkan kejadian sentuh dan pisahkan perubahan posisi dari lapisan dasar. | `MapEngine.kt` `MapForeground.kt` | `MapDetailsTest.movingGpsDoesNotInvalidateTilesButRoutesAndStylesDo` | Diterapkan |
| M08 | Lokasi Saya memprioritaskan GPS yang masih valid, mengarahkan kamera dan menampilkan usia posisi terakhir. | `LocationSearch.kt` `MapUI.kt` `MapEngine.kt` | `TrailScreenTest.freshSatelliteWinsOverNewerPassiveEstimateWhenOpeningMap` | Diterapkan |
| M09 | Jelajah bebas, ikuti lokasi ke utara dan ikuti arah. GPS tetap diterima ketika kamera dilepas. | `MapUI.kt` `Navigation.kt` | `TrailScreenTest.gpsOnMainMapCentersCachedFixKeepsReceiverOnPanAndRestoresAfterSignalLoss` | Diterapkan · Sensor arah fisik perlu HP. |
| M10 | Panah tepi menunjukkan posisi di luar layar, lalu titik muncul lagi ketika terlihat. | `MapForeground.kt` | `Visual42Test.offscreenLocationRemainsClearOfMapControlsInBothOrientations` | Diterapkan |
| M11 | Tampilkan lingkaran ketelitian dan arah hadap hanya ketika bacaan sensor dapat dipakai. | `MapForeground.kt` `Navigation.kt` `Sensors.kt` | `Visual42Test.rawGpsPositionIsIndependentOfRotatedViewport` | Diterapkan · Akurasi kompas perlu HP. |
| M12 | Haluskan perpindahan indikator di layar, pisahkan posisi lama dari navigasi dan rekaman asli. | `MapForeground.kt` `LocationSearch.kt` | `TrailScreenTest.gpsStaleFixNeverMovesCameraAndPanKeepsRecordingIndependent` | Diterapkan |
| M13 | Gambar GPX aktif dengan koordinat layar, lapisan kontras, dan garis setapak yang menyesuaikan skala. | `MapForeground.kt` `TrailLines.kt` | `MapDetailsTest.inspectStepsBridgeAndAccessAcrossTileSeamsInBothPalettes` | Diterapkan |
| M14 | Jaga ruang untuk nama gunung, pos, air, simpang dan kontur. Gambar ulang simbol dan teks tegak sesuai posisi sekarang. | `MapLabels.kt` `MapInk.kt` `MapEngine.kt` `Relief.kt` | `MapLabelsTest.titlesAvoidEachOtherMarkersAndContourText` | Diterapkan |
| M15 | Cubit, putar dan perbesar satu tangan atau periksa detail memakai kaca pembesar di titik pilihan. | `MapGestures.kt` `MapPlane.kt` `MapEngine.kt` | `TrailScreenTest.oneHandZoomAndTwoFingerTapKeepAnOffCentreAnchor` | Diterapkan · Kenyamanan di bawah sinar matahari perlu HP. |

## Jelajah Bumi · 15

| Kode | Hasil yang dapat diperiksa | Implementasi | Uji PC | Status |
|---|---|---|---|---|
| E08 | Putar globe dengan momentum yang melambat dan dapat dihentikan sentuhan. | `OrbitView.kt` | `TrailScreenTest.earthGlobeSelectsMountainSwitchesToPhotoAndKeepsSettings` | Diterapkan · Rasa momentum perlu perangkat. |
| E09 | Cubit dengan titik tumpu geografis, termasuk ketika globe diputar. | `OrbitCamera.kt` `OrbitView.kt` | `OrbitTest.movingPinchKeepsTheGeographicAnchorUnderTheFingers` | Diterapkan |
| E10 | Peralihan citra dunia, regional dan puncak menurut posisi dan skala. | `OrbitRaster.kt` `EarthMap.kt` | `EarthAssetTest.globeAndSummitProjectionAgreeWithTheSameTexturePosition` | Diterapkan |
| E11 | Penyaringan citra dan penajaman terkendali saat diperbesar. | `OrbitRaster.kt` `SurfaceFilter.kt` | `EarthAssetTest.nativeShaderCompilesBothProgramsAndSoftwareCanvasUsesRealProjectedImage` | Diterapkan · Jalur perangkat keras perlu HP. |
| E12 | Pertahankan gambar terakhir sampai proyeksi baru, label dan posisi siap bersama. | `OrbitView.kt` | `TrailScreenTest.earthGlobeSelectsMountainSwitchesToPhotoAndKeepsSettings` | Diterapkan · Pengukuran kedipan GPU perlu HP. |
| E13 | Pencahayaan bola dan relief dari data elevasi lokal di wilayah yang tercakup. | `OrbitRaster.kt` `OrbitRelief.kt` | `EarthAssetTest.fallbackUsesElevationWithoutPaintingOverThePhotoOrCreatingTerrainOffshore` | Diterapkan |
| E14 | Tepi atmosfer dan luar bola transparan tanpa mengambil titik di belakang bumi. | `OrbitRaster.kt` `SurfaceFilter.kt` `OrbitCamera.kt` | `OrbitTest.hiddenHemisphereSpaceAndPolesNeverMasqueradeAsAHit` | Diterapkan · Pemetaan dan batas bola diuji pada CPU. |
| E15 | Perjalanan kamera menuju hasil pencarian dan gunung melalui lintasan pendek. | `OrbitCamera.kt` `OrbitView.kt` | `OrbitTest.flightsUseShortArcAndSettleAtTheExactDestination` | Diterapkan |
| E16 | Kelilingi area yang dipilih secara otomatis dan ambil alih lewat gestur. | `OrbitView.kt` `EarthScreen.kt` | `Visual42Test.mountainOrbitKeepsRealSummitInViewWithoutCumulativeDrift` | Diterapkan |
| E17 | Bawa pusat, sudut dan skala setara saat pindah antara globe, peta dan medan jika proyeksi memungkinkan. | `EarthScreen.kt` `MainActivity.kt` `MapUI.kt` `TerrainView.kt` | `TrailScreenTest.sameCursorSurvivesReturningFromGlobeAndSwitchingToTerrain` | Diterapkan · Penyesuaian skala dibatasi proyeksi tujuan dan mode mengikuti. |
| E18 | Jalur GPX dan penanda vektor tetap di atas citra, dengan pemisahan segmen. | `OrbitView.kt` `OrbitCamera.kt` | `Visual42Test.longGpxCullingPreservesCrossingEdgesAndSource` | Diterapkan |
| E19 | Atur prioritas nama gunung dan penanda di bidang yang terlihat. | `OrbitView.kt` | `TrailScreenTest.earthSearchFlyAndManualPinDoNotModifyTheTrail` | Diterapkan |
| E20 | Pisahkan gambar permukaan, teks, penanda GPS dan indikator simulasi. | `OrbitView.kt` `GlobeLocation.kt` | `TrailScreenTest.globeGpsCanDetachAndRecenterWithoutCreatingATrack` | Diterapkan |
| E21 | Pilih area yang masuk cakupan dan tampilkan informasi citra rinci untuk jalur. | `OrbitRaster.kt` `OrbitCoverage.kt` | `OrbitCoverageTest.clipsSparseGpxAndUnionsAllCoincidentTiles` | Diterapkan |
| E22 | Ikuti tur dengan cadangan gambar di tepi dan geser proyeksi tanpa mengulang penguraian citra setiap bingkai. | `OrbitView.kt` `OrbitJourney.kt` | `TrailScreenTest.earthTourCanDetachWithoutPausingAndPickTheSame3dProgress` | Diterapkan |

## Tur GPX · 20

| Kode | Hasil yang dapat diperiksa | Implementasi | Uji PC | Status |
|---|---|---|---|---|
| T01 | Ikuti indikator secara kontinu tanpa menggambar ulang semua ubin untuk setiap perubahan kecil. | `RoutePlayer.kt` `MapEngine.kt` | `TrailScreenTest.playbackFollowsUntilPanAndRejoinsWithoutPausingInFullscreen` | Diterapkan |
| T02 | Gunakan waktu tampilan dan pembatas langkah setelah jeda agar gerak stabil pada laju layar berbeda. | `PlaybackClock.kt` `RoutePlayer.kt` | `PlaybackClockTest.progressIsIndependentOfRefreshAndSamplingDensity` | Diterapkan |
| T03 | Masuk kembali ke jalur dengan transisi halus yang mempertahankan orientasi dan skala. | `MapPlane.kt` `MapEngine.kt` `OrbitView.kt` `TerrainCamera.kt` | `Visual42Test.terrainRejoinUsesShortTurnAndRejectsRemoteOrBrokenLegs` | Diterapkan · Durasi yang ditetapkan perlu diukur pada layar. |
| T04 | Tampilkan bagian rute di depan indikator mengikuti arah putar. | `RouteIndex.kt` `RoutePlayer.kt` `MapPlane.kt` | `NavigationFourTest.cameraLeadNeverMovesMarkerOutOfBoundsOrChangesRotation` | Diterapkan |
| T05 | Antisipasi tikungan dan saring perubahan arah di batas 0° dan 360°. | `PlaybackClock.kt` `Skyline.kt` `RoutePlayer.kt` | `MountainLightTest.walkingStaysOnOneLegAndCinematicTurnsTakeShortestArc` | Diterapkan |
| T06 | Pertahankan tikungan, titik berimpit dan sisi lintasan pergi atau pulang lewat indeks pecahan. | `RouteIndex.kt` `RoutePlayer.kt` | `Visual42Test.directResumeKeepsWhichSideOfAnOverlap` | Diterapkan |
| T07 | Putuskan garis dan beri jeda di perpindahan segmen, termasuk saat mundur. | `PlaybackClock.kt` `MapForeground.kt` `TerrainScene.kt` | `Visual42Test.reverseHandlesOverlapLimitAndGaps` | Diterapkan |
| T08 | Lepas kamera dengan menggeser sambil melanjutkan pemutaran. | `RouteExplorer.kt` `OrbitJourney.kt` `TerrainView.kt` | `TrailScreenTest.playInTerrainKeepsMovingDuringPanAndRefocusesInFullscreen` | Diterapkan |
| T09 | Cubit dan putar tanpa menghentikan tur. Ketuk biasa tidak melepas kamera. | `MapGestures.kt` `OrbitView.kt` `TerrainView.kt` | `TrailScreenTest.playbackFollowsUntilPanAndRejoinsWithoutPausingInFullscreen` | Diterapkan |
| T10 | Tombol ikuti dan opsi kembali otomatis setelah jeda interaksi. Mode bebas eksplisit dipertahankan. | `RoutePlayer.kt` `TerrainView.kt` | `TrailScreenTest.holdAndPanDelayAutomaticFollowUntilEightSecondsAfterRelease` | Diterapkan |
| T11 | Teruskan kursor, arah dan kecepatan saat pindah tampilan atau menekan Kembali. | `MainActivity.kt` `RoutePlayer.kt` `OrbitJourney.kt` | `TrailScreenTest.sameCursorSurvivesReturningFromGlobeAndSwitchingToTerrain` | Diterapkan |
| T12 | Sinkronkan titik di grafik dengan jarak, elevasi dan kemiringan. | `RouteChart.kt` `RouteExplorer.kt` `TerrainFlight.kt` | `TrailScreenTest.tapOnRouteMovesProfileAndTwoFingersZoomInsidePreview` | Diterapkan |
| T13 | Pos terdekat berikutnya mengikuti arah perjalanan. Jeda otomatis tersedia jika pos ditemukan. | `RoutePlayer.kt` `FieldTools.kt` `TerrainFlight.kt` | `Visual42Test.automaticPauseStopsAtRealPostInEitherDirectionAndResumesWithoutRetrigger` | Diterapkan |
| T14 | Kontrol putar, ikuti dan kecepatan tetap terjangkau di kedua orientasi dan layar penuh. | `RouteExplorer.kt` `OrbitJourney.kt` `TerrainFlight.kt` | `TrailScreenTest.horizontalGlobeTourKeepsProgressAboveTheControls` | Diterapkan |
| T15 | Pilih ruas atau segmen tertentu dengan batas yang sesuai titik asli. | `RoutePlayer.kt` `RouteIndex.kt` `RouteExplorer.kt` | `PlaybackClockTest.selectedFractionalEndsAreExactAndRestartAtTheCorrectEdge` | Diterapkan |
| T16 | Balik arah perjalanan, termasuk arah kamera dan urutan segmen. | `PlaybackClock.kt` `TerrainFlight.kt` `Skyline.kt` | `Visual42Test.reverseOnShortLegUsesTheReverseBearingAndNeverLooksPastABreak` | Diterapkan |
| T17 | Ulangi tur dan pertahankan penanda terakhir menurut identitas isi jalur. | `RoutePlayer.kt` `RouteIndex.kt` | `Visual42Test.backStackNeverConfusesTwoToursOrPassesAcrossTheSamePoint` | Diterapkan · Siklus dan penyimpanan diuji per komponen. |
| T18 | Enam gaya kamera tersedia di medan. Tampilan 2D dan globe memiliki ikhtisar, mengikuti dan geser bebas. | `TerrainView.kt` `Skyline.kt` `Graphics.kt` | `Visual42Test.cameraUsesDistinctPerspectivesAndReverseBearing` | Diterapkan · Sudut mata dan tampilan sinematik memakai 3D. |
| T19 | Kecepatan 0,1×, 0,25×, 0,5× awal, 1×, 2×, 4× dan 12× lama dengan batas berdasarkan zoom. | `PlaybackClock.kt` `RoutePlayer.kt` `Graphics.kt` | `Visual42Test.oneHourVirtualPlaybackSurvivesAllRatesRepeatedLegsAndDirectionChanges` | Diterapkan |
| T20 | Aktifkan Asli jika urutan waktu GPX sah. Pertahankan waktu berhenti dan celah. | `PlaybackClock.kt` `RouteIndex.kt` | `Visual42Test.replayUsesFileTimeIncludingStationaryWaits` | Diterapkan |

## Medan 3D · 20

| Kode | Hasil yang dapat diperiksa | Implementasi | Uji PC | Status |
|---|---|---|---|---|
| D01 | Sesuaikan resolusi bergerak menurut pilihan, waktu olah, memori dan kondisi daya. | `TerrainCamera.kt` `TerrainView.kt` | `Visual42Test.qualityFollowsMemoryHeatAndSustainedCosts` | Diterapkan |
| D02 | Pertahankan hasil diam hingga 2.048 piksel dan dekat hingga 2.560 ketika ruang memadai. | `TerrainCamera.kt` `TerrainView.kt` | `TerrainCameraTest.denseCloseUpUsesSparePixelsOnlyAfterMotionStops` | Diterapkan |
| D03 | Pertahankan kisi rapat di dekat pengamat dan renggangkan bagian jauh menurut luas tampilan. | `TerrainScene.kt` | `MapDetailsTest.realLandscapesRemainDistinctAndReachHighResolutionInFiveRegions` | Diterapkan |
| D04 | Prioritaskan bentuk di sekitar koridor dan pertahankan simpul elevasi sumber. | `TerrainScene.kt` `TerrainGrid.kt` | `CorridorVerificationTest.allCorridorNodesMatchPinnedGeographicSourceAndSharedEdges` | Diterapkan |
| D05 | Pilih pusat blok mendatang di depan kamera untuk mengurangi peralihan terlambat. | `TerrainView.kt` `TerrainFlight.kt` | `MapDetailsTest.flightMarkerStaysCentredAcrossYawTiltAndZoomWithoutJoiningSegments` | Diterapkan · Perpindahan diuji. Latensi blok di HP belum diukur. |
| D06 | Gunakan kembali larik kedalaman, saring segitiga di luar layar dan pertahankan tepi kisi bersama. | `TerrainScene.kt` | `EarthAssetTest.repeatedTerrainFramesUseRealElevationAndRecoverAfterInterruptedSunlight` | Diterapkan |
| D07 | Haluskan siluet terhadap langit dan garis GPX. Periksa kedalaman sebelum menggambar jalur. | `TerrainScene.kt` | `EarthAssetTest.repeatedTerrainFramesUseRealElevationAndRecoverAfterInterruptedSunlight` | Diterapkan |
| D08 | Gambar GPX dan simbol pada ukuran layar dengan proyeksi yang sama dengan relief. | `TerrainScene.kt` `TerrainView.kt` | `EarthAssetTest.movingAtlasKeepsTheTourAlignedAtEveryInteractiveResolution` | Diterapkan · Geometri dan kedalaman diperiksa. Ketajaman tampilan perlu HP. |
| D09 | Hitung arah cahaya dari permukaan asli tanpa mengubah ketinggian tersimpan. | `TerrainScene.kt` `Skyline.kt` | `MountainLightTest.sunSeasonTimeZonesAndShading` | Diterapkan |
| D10 | Pilihan bayangan mati, ringan dan detail. Redupkan bagian terhalang lereng secara bertahap. | `TerrainScene.kt` `Graphics.kt` | `EarthAssetTest.repeatedTerrainFramesUseRealElevationAndRecoverAfterInterruptedSunlight` | Diterapkan |
| D11 | Perjelas jarak lewat perspektif dan perubahan warna permukaan jauh. | `TerrainScene.kt` | `MapDetailsTest.landscapeUsesLocalHeightsAndClipsPathsAndWaterAtRealCoordinates` | Diterapkan · Warna dan perspektif diperiksa melalui pratinjau. |
| D12 | Saring citra di sudut rendah dan campur tepi citra dengan relief setempat. | `TerrainScene.kt` `EarthAtlas.kt` | `EarthAssetTest.photographyRespectsSlopeMaskDrapeAndRecordedGeometry` | Diterapkan |
| D13 | Sesuaikan interval kontur dengan resolusi dan zoom serta bedakan kontur indeks. | `TerrainCamera.kt` `TerrainScene.kt` | `TerrainCameraTest.contoursStayCoarserOnTheCoarseDem` | Diterapkan |
| D14 | Periksa punggungan dan lembah dari profil elevasi dan garis pandang berbasis data. | `Skyline.kt` `TerrainScene.kt` | `MountainLightTest.ridgeRequiresActualHeights` | Diterapkan |
| D15 | Bedakan kemiringan permukaan, ketinggian dan kemiringan jalur. | `TerrainScene.kt` `TerrainView.kt` | `MapDetailsTest.rotatePreviewAndSettleInDenseSlopeModeAtPhoneAspect` | Diterapkan |
| D16 | Arah matahari mengikuti tanggal, waktu, lokasi dan zona waktu. | `Skyline.kt` `MountainLight.kt` `TerrainView.kt` | `MountainLightTest.sunSeasonTimeZonesAndShading` | Diterapkan |
| D17 | Periksa penampang melintang pada kursor perjalanan dengan sampel kosong jika tidak ada data. | `Skyline.kt` `MountainLight.kt` | `MountainLightTest.ridgeRequiresActualHeights` | Diterapkan |
| D18 | Panorama 360° dari titik terpilih memakai medan dan posisi mata yang sama dengan simulasi jalan. | `TerrainView.kt` `TerrainScene.kt` | `MountainLightTest.walkingStaysOnOneLegAndCinematicTurnsTakeShortestArc` | Diterapkan · Proyeksi diperiksa, satu putaran fisik belum diukur. |
| D19 | Simulasikan berjalan 1,7 m di atas permukaan, mengikuti arah GPX dari mata pendaki. | `TerrainScene.kt` `Skyline.kt` | `MountainLightTest.walkingStaysOnOneLegAndCinematicTurnsTakeShortestArc` | Diterapkan |
| D20 | Tampilkan kerapatan sumber elevasi dan batas cakupan di area pengamatan. | `TerrainView.kt` `MapProbe.kt` | `TrailScreenTest.probeShowsCorridorAtSummitAndCanBeTurnedOff` | Diterapkan |

## Performa, mesin grafis dan ukuran · 12

| Kode | Hasil yang dapat diperiksa | Implementasi | Uji PC | Status |
|---|---|---|---|---|
| P01 | Gunakan akselerasi Canvas dan program Android 13+ untuk proyeksi bola serta penajaman. Sediakan jalur CPU. | `SurfaceFilter.kt` `OrbitView.kt` `TerrainView.kt` | `EarthAssetTest.nativeShaderCompilesBothProgramsAndSoftwareCanvasUsesRealProjectedImage` | Diterapkan · Kompilasi kompatibilitas dan jalur CPU diuji. Hasil GPU perlu perangkat. |
| P02 | Atur laju animasi otomatis atau batasi ke 30 dan 60 sesuai pilihan dan kondisi. | `Graphics.kt` `RoutePlayer.kt` `OrbitView.kt` | `TrailScreenTest.graphicChoicesPersistAndResetWithoutChangingOtherSettings` | Diterapkan · Angka yang dipilih adalah batas. FPS nyata belum diukur. |
| P03 | Gunakan kembali penampung piksel, citra dan geometri serta batasi alokasi. | `TerrainScene.kt` `OrbitRaster.kt` `TileBackdrop.kt` | `EarthAssetTest.repeatedTerrainFramesUseRealElevationAndRecoverAfterInterruptedSunlight` | Diterapkan · Profil alokasi dan GC Motorola belum diukur. |
| P04 | Baca dan uraikan citra serta medan di latar dengan pemilihan blok geografis. | `TerrainView.kt` `OrbitView.kt` `EarthAtlas.kt` | `EarthAssetTest.everyImageDecodesAtTheRecordedGeographicBounds` | Diterapkan |
| P05 | Antisipasi pergerakan dan pertahankan area sekitar layar selama anggaran memori cukup. | `MapEngine.kt` `TileBackdrop.kt` `TerrainView.kt` | `MapDetailsTest.firstRotationHasARealParentBeforeAnOffscreenTileHasEverBeenDrawn` | Diterapkan · Keuntungan waktu muat perlu perangkat. |
| P06 | Sesuaikan cache dengan memori bebas dan pangkas saat ruang berkurang. | `TileBackdrop.kt` `TerrainCamera.kt` `EarthAtlas.kt` | `MapDetailsTest.backdropReturnsReferencesWhenHeapPressureRises` | Diterapkan |
| P07 | Gabungkan permintaan gerak dan batalkan detail yang tergantikan. | `TerrainView.kt` `TerrainScene.kt` `OrbitView.kt` `MapEngine.kt` | `EarthAssetTest.movingAtlasKeepsTheTourAlignedAtEveryInteractiveResolution` | Diterapkan |
| P08 | Batasi pemeriksaan jalur panjang dengan indeks ruang dan blok titik, tanpa mengubah GPX. | `OrbitCamera.kt` `ProjectedTrack.kt` `RouteIndex.kt` | `Visual42Test.longGpxCullingPreservesCrossingEdgesAndSource` | Diterapkan |
| P09 | Kurangi beban saat suhu meningkat dan pulihkan kualitas dengan ambang yang berbeda. | `Graphics.kt` `TerrainCamera.kt` | `Visual42Test.qualityFollowsMemoryHeatAndSustainedCosts` | Diterapkan · Tekanan disimulasikan. Suhu nyata perlu HP. |
| P10 | Sesuaikan beban saat merekam atau menghemat daya. Seluruh perubahan ada di sisi tampilan. | `Graphics.kt` `TerrainView.kt` `OrbitView.kt` | `TrailScreenTest.gpsStaleFixNeverMovesCameraAndPanKeepsRecordingIndependent` | Diterapkan · Belum ada pengukuran baterai nyata. |
| P11 | Pisahkan tujuh kegiatan dalam pengukuran lokal. Laporkan P95, P99, keterlambatan, heap, jeda gambar dan respons sentuh. | `RenderMonitor.kt` `MapEngine.kt` `OrbitView.kt` `TerrainView.kt` | `Visual42Test.renderMetricsSeparateTouchAndFreshFrames` | Diterapkan |
| P12 | Padatkan koordinat secara reversibel dan periksa hasil setelah R8, penyelarasan dan tanda tangan. | `CatalogStream.kt` `OfflineData.kt` `Places.kt` | `Catalog42Test.allPeakAndPoiBytesAndOrderAreReversible` | Diterapkan |

## Uji tambahan

- Untuk **M03**, `TrailScreenTest.lateNarrowLayoutRestoresTheSameMapWithoutLosingTheTrail` memaksakan penyangga sempit setelah gambar muncul. Uji memeriksa isi gambar peralihan, kembalinya ukuran, jumlah piksel sorotan, posisi kamera dan identitas tampilan.
- Uji **M03 dan P05** di `Visual42Test.rotationReserveCoversTheDiagonalAndLeavesSpaceForRecording` memeriksa ruang putar pada 360 sudut, tiga ukuran dan beberapa batas memori. Ini pengujian perhitungan, tanpa mengukur RAM perangkat.
- Untuk **M03 dan M05**, `TrailScreenTest.coldRotationRetainsTheMapWithPreloadingDisabled` mengulang gerakan yang sama dalam mode Hemat. Uji memeriksa bahwa permintaan tambahan benar-benar dinonaktifkan.

- Untuk **M13**, `Visual42Test.everyViewportParityCentresNativeTrailsOnWholePixels` menguji keselarasan piksel pada ukuran layar genap dan ganjil. `TrailScreenTest.measureFromMapUndoRedoProfileAndSaveACopy` membandingkan warna jalur saat sorotan aktif dan nonaktif sebelum menguji sketsa.
- Uji **M14** di `MapDetailsTest.summitAndDistanceStayUprightAndTheSameSizeUntilNewTilesArrive` membandingkan piksel nama puncak dan label jarak pada 18 kombinasi sudut dan zoom, kemudian memeriksa pergeseran dan pergantian jalur.
- **M14**. `MapDetailsTest.slopeContoursRetainTheirPixelWidthEvenWhenBitmapDpiChanges` memeriksa lebar garis pada dua nilai DPI gambar dengan ukuran dan skala tampilan yang sama.
- Di luar daftar utama, `Visual42Test.codeCellShowsPhysicalEdgesAndKeepsPrecisionForSmallAreas` memeriksa lebar dan tinggi sel Plus Code. `TrailScreenTest.featureFinderFiltersSelectsAPlanAndPreservesSearchOnReturn` membuka batas sel melalui pencarian pada tingkat pembesaran 20.
- **P11**. `Visual42Test.transformedTileCanReactImmediatelyWhileRealDetailIsStillPending` memisahkan gerak langsung dan penggambaran rinci. Penghitungan waktu satu area tidak ikut terbawa ke area yang berbeda.

## Pemeriksaan ulang

Setelah uji komputer lengkap, jalankan `node scripts/report-42.mjs`. Pemeriksa mencocokkan 82 kode unik beserta berkas Kotlin dan nama uji dengan keluaran XML Gradle. Galeri lokal menyandingkan tangkapan simulasi 4.1.0 dan 4.2.0, bila keduanya ada. Tangkapan dan data pengujian tetap di komputer.
