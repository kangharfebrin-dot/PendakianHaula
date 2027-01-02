# Haula 4.3.0 · 105 penyempurnaan

[Ringkasan rilis](haula-4.3.0.md) · [Panduan penggunaan](../../PANDUAN.md) · [Pemeriksaan rilis](../../VERIFIKASI.md) · [Sumber dan lisensi](../../SUMBER.md)

Setiap baris memetakan satu butir usulan ke perilaku aplikasi, berkas utama dan satu uji terkait. Kode ini hanya untuk penelusuran rilis 4.3.0. Kode fitur lama pada menu Cari fitur tidak berubah. Beberapa perubahan berjalan otomatis dan tidak menambah menu tersendiri.

Uji komputer memakai data simulasi atau aset lokal. Satu uji dapat mencakup beberapa baris atau hanya bagian yang dapat disimulasikan. Baris GPU, getaran, suhu, daya dan GPS nyata tetap memerlukan pengukuran pada HP. Tidak ada angka FPS Motorola atau hasil pendakian lapangan dalam daftar ini.

Berkas berada di [aplikasi](../../app/src/main/java/id/haula/trail), [uji logika](../../app/src/test/java/id/haula/trail), [simulasi Android](../../app/src/hostUi/java/id/haula/trail) dan [uji arsip](../../app/src/fullMapTest/java/id/haula/trail).

## Peta 2D · 15

| Kode | Fitur | Implementasi | Uji PC terkait | Perilaku dan batas |
|---|---|---|---|---|
| M16 | Cache bertingkat berdasarkan zoom | `TileBackdrop.kt` `MapEngine.kt` | `MapDetailsTest.backdropReturnsReferencesWhenHeapPressureRises` | Penyimpanan ubin di RAM mengutamakan skala aktif dan tetangganya. Batas menyusut ketika ruang memori menipis. |
| M17 | Prediksi gerakan menurut kecepatan jari | `MapGestures.kt` `MapMotion.kt` `MapEngine.kt` | `Map43Test.flingAndPredictionAreBoundedEvenAtVeryHighSpeed` | Perkiraan arah dan kecepatan geser dibatasi agar tidak mengejar ubin jauh setelah jari berhenti. |
| M18 | Prediksi koridor GPX | `MapMotion.kt` `MapEngine.kt` | `Map43Test.nearbyCorridorCannotPreloadAcrossGpxBreak` | Siapkan ubin beberapa titik di depan selama mengikuti GPX, sesuai arah pemutaran. Berhenti di batas segmen. |
| M19 | Pembaruan sebagian area peta | `MapEngine.kt` `MapForeground.kt` | `MapDetailsTest.movingGpsDoesNotInvalidateTilesButRoutesAndStylesDo` | Pada kamera diam, batasi permintaan gambar ulang ke sekitar indikator dan arah. Android tetap bisa menggambar bidang lebih luas. |
| M20 | Peralihan bertahap ke detail asli | `MapEngine.kt` `MapMotion.kt` `TileBackdrop.kt` `Relief.kt` | `Map43DrawingTest.fadeRevealsTheNativeTileWithNoStaleLayerRemaining` | Redupkan ubin skala sebelumnya selama 145 milidetik ketika detail asli siap dan ada gambar induk yang sesuai. Jika belum ada ubin di tepi layar, gunakan relief setempat yang sudah terbaca. |
| M21 | Garis jalur vektor pada resolusi layar selama gestur | `TrailLines.kt` `MapForeground.kt` `MapEngine.kt` | `Map43DrawingTest.vectorFootpathsSurviveTwoLevelsOfZoomUntilMorePreciseTilesArrive` | Gambar GPX pada layar. Gunakan kembali garis setapak di sekitar hingga dua tingkat pembesaran saat menunggu ubin tujuan. Pada tampilan dengan akselerasi grafis, gambar setapak langsung. Saat gestur tanpa akselerasi grafis, peta menggambarnya di latar lalu mengembalikan vektor pada layar setelah gerakan reda. |
| M22 | Anti-aliasing adaptif | `MapForeground.kt` `TrailLines.kt` | `Map43Test.geographicInkAndLiveChangesStayIndependentFromTheBase` | Sesuaikan tepi, ketebalan minimum dan penghalusan garis terhadap skala serta mode kontras. |
| M23 | Stabilitas label antarbingkai | `MapInk.kt` | `MapDetailsTest.summitAndDistanceStayUprightAndTheSameSizeUntilNewTilesArrive` | Pertahankan label yang sudah terbaca jika masih muat. Sisakan tempat untuk tombol, titik GPS dan penanda. |
| M24 | Angka kontur tegak | `MapInk.kt` `Relief.kt` | `Map43DrawingTest.elevationNumeralsStayUprightAndDisappearWhenHidden` | Proyeksikan angka ketinggian ke layar, lalu gambar teks dalam posisi tegak pada zoom 12 ke atas saat kontur aktif. |
| M25 | Momentum geser sesuai kecepatan sentuhan | `MapGestures.kt` `MapMotion.kt` | `Map43Test.flingAndPredictionAreBoundedEvenAtVeryHighSpeed` | Sesuaikan durasi dan jarak luncur dengan kecepatan sentuhan. Sentuhan baru menghentikan luncuran. |
| M26 | Pembesaran bertahap di titik ketukan | `MapGestures.kt` `MapMotion.kt` | `Map43Test.zoomPivotStaysAtFingerFromStartToFinish` | Ketuk dua kali untuk memperbesar dengan titik acuan tetap di bawah jari. |
| M27 | Ketebalan jalur menurut skala geografis dan layar | `MapForeground.kt` `MapMotion.kt` | `Map43Test.geographicInkAndLiveChangesStayIndependentFromTheBase` | Hitung lebar garis menurut jarak di lapangan, tingkat pembesaran dan kepadatan layar. |
| M28 | Kontras satelit dan medan | `MapForeground.kt` `TrailLines.kt` | `MapDetailsTest.inspectStepsBridgeAndAccessAcrossTileSeamsInBothPalettes` | Gunakan tepian kontras dan warna jalur yang berbeda di atas foto, relief dan latar terang. |
| M29 | Prioritas detail di pusat perhatian | `MapEngine.kt` `MapMotion.kt` | `MapDetailsTest.firstRotationHasARealParentBeforeAnOffscreenTileHasEverBeenDrawn` | Gambar area terlihat dahulu, lalu siapkan maksimal lima pekerjaan tambahan per putaran untuk fokus, rute dan tepi. |
| M30 | Pemulihan peta setelah dari latar belakang | `MapEngine.kt` `MapUI.kt` | `TrailScreenTest.map43ResumeKeepsTheDrawnFrameAndItsViewport` | Hentikan prediksi dan gerak saat halaman masuk latar. Pertahankan kamera dan minta ulang detail yang belum selesai ketika kembali. |

## GPS dan arah · 15

| Kode | Fitur | Implementasi | Uji PC terkait | Perilaku dan batas |
|---|---|---|---|---|
| G01 | Penyaringan tampilan posisi adaptif | `GpsDisplay.kt` `MapUI.kt` `LocationSearch.kt` | `TrailScreenTest.gpsOnMainMapCentersCachedFixKeepsReceiverOnPanAndRestoresAfterSignalLoss` | Pusatkan segera pada lokasi tersedia. Filter dimulai dari bacaan langsung pertama. Ketukan Lokasi saya mengatur ulang penyaringan tampilan. |
| G02 | Kalman untuk indikator visual | `GpsDisplay.kt` `MapUI.kt` | `Gps43Test.noPredictionAcrossSilenceOrNewSegment` | Redam pergeseran kecil dalam meter dengan memperhitungkan ketelitian, waktu dan gerak. Data rekaman tetap terpisah. |
| G03 | Deteksi kemungkinan pantulan sinyal | `GpsDisplay.kt` `MapUI.kt` | `TrailScreenTest.gps43PanDoesNotHideTheWarningOrCoverTheElevationChip` | Tampilkan dugaan pantulan bila sinyal melemah bersama pergeseran tidak wajar. Peringatan menggantikan label GPS biasa sambil menunggu konfirmasi. Penyebab fisiknya belum diketahui. |
| G04 | Analisis kekuatan sinyal C/N₀ | `SignalStatus.kt` `SignalHistory.kt` | `Gps43Test.dualFrequencyKeepsOnePointAndTheStrongestCarrier` | Gabungkan laporan beberapa frekuensi per satelit dan tampilkan kekuatan sinyal yang tersedia. |
| G05 | Diagram satelit di langit | `SignalStatus.kt` `SignalHistory.kt` `ReceiverPanel.kt` | `TrailScreenTest.gps43SkyAndSignalFollowTheReceiverAndClearWhenItStops` | Posisi di diagram berasal dari azimut dan elevasi penerima. Bedakan satelit terlihat dan satelit yang dipakai. |
| G06 | Riwayat kualitas GPS langsung | `SignalHistory.kt` `ReceiverPanel.kt` | `Gps43Test.historyHandlesGapsAndDoesNotStoreCoordinates` | Tampilkan riwayat satu menit tanpa menyimpan koordinat. Biarkan celah saat laporan tidak tersedia. |
| G07 | Deteksi loncatan posisi | `GpsDisplay.kt` | `Gps43Test.duplicateSamplesAndDisagreeingSpikesDoNotMoveTheCamera` | Tahan lompatan besar di layar hingga ada bacaan berbeda waktu yang sesuai. Mulai ulang setelah jeda panjang. |
| G08 | Gabungan kompas, langkah dan kecepatan | `WalkPreview.kt` `GpsDisplay.kt` `Navigation.kt` | `Gps43Test.stepHintNeedsFreshMotionAndNeverBecomesGps` | Gunakan detektor langkah, kompas dan laju terakhir bila tersedia untuk sketsa saat GPS hilang. |
| G09 | Kalibrasi saat berhenti | `GpsDisplay.kt` | `Gps43Test.noPredictionAcrossSilenceOrNewSegment` | Ukur sebaran saat diam dan turunkan gerak titik bila sampel stabil. Tidak mengubah kalibrasi perangkat. |
| G10 | Stabilisasi arah ketika berjalan perlahan | `GpsDisplay.kt` `Navigation.kt` | `Gps43Test.slowWalkDoesNotSpinAcrossNorth` | Redam goyangan pada kecepatan rendah, termasuk saat arah melewati utara. |
| G11 | Estimasi sementara saat kehilangan satelit | `WalkPreview.kt` `GpsDisplay.kt` `MapForeground.kt` | `Gps43Test.stepHintNeedsFreshMotionAndNeverBecomesGps` | Opsi sketsa ungu dibatasi hingga 25 detik sejak lokasi terakhir dan 30 langkah. Sketsa tidak masuk riwayat, alarm atau ekspor. |
| G12 | Pembedaan arah pergi dan kembali di jalur bertumpuk | `GpsDisplay.kt` `TrackService.kt` `Tracking.kt` | `Gps43Test.overlappingLegsOfferDirectionWithoutJumpingProgress` | Bandingkan arah gerak dengan dua ruas bertumpuk. Beri petunjuk tanpa otomatis melompati bagian jalur. |
| G13 | Peringatan sesuai ketelitian GPS | `GpsDisplay.kt` `TrackService.kt` | `Gps43Test.weakBorderRequiresOneMoreSampleThanClearDeviation` | Konfirmasi penyimpangan dengan dua atau tiga bacaan menurut ketelitian. Gunakan ambang berbeda untuk memulihkan status. |
| G14 | Perbandingan kondisi penerimaan | `CanopyCheck.kt` `ReceiverPanel.kt` | `FieldClinicTest.labelledCoverIsIndependentOfMotionAndNoFixIsInvented` | Bandingkan sampel dari tempat terbuka, vegetasi rapat dan lembah. Hasil lapangan perlu dikumpulkan di HP. |
| G15 | Pencarian adaptif terhadap daya dan sinyal | `Acquisition.kt` `TrackService.kt` | `Gps43Test.signalCanExtendOrShortenSearchWithoutOverridingPowerSaving` | Batasi pencarian cepat saat sinyal lemah sesuai daya dan satelit yang terpakai, lalu kembali ke interval pilihan. |

## Jelajah Bumi · 15

| Kode | Fitur | Implementasi | Uji PC terkait | Perilaku dan batas |
|---|---|---|---|---|
| E23 | Proyeksi GPU pada lebih banyak tingkat zoom | `SurfaceFilter.kt` `OrbitView.kt` | `Earth43Test.texturesAreBoundedAndTheRegionalShaderUsesTheSameCentres` | Perluas proyeksi berbantuan GPU hingga tingkat 3,45 pada perangkat sesuai. Jalur CPU tetap tersedia. Belum diukur pada GPU Motorola. |
| E24 | Penggunaan ulang tekstur GPU | `OrbitLight.kt` `OrbitView.kt` `SurfaceFilter.kt` | `Earth43Test.texturesAreBoundedAndTheRegionalShaderUsesTheSameCentres` | Gunakan ulang tekstur global dan mosaik wilayah pada skala yang sama. Lepaskan ketika tak diperlukan atau memori menipis. |
| E25 | Tingkat resolusi tekstur dinamis | `OrbitLight.kt` `OrbitRaster.kt` | `Orbit43Test.closeFlightsDoNotTakeAsLongAsCrossCountry` | Pilih tingkat sampel citra berdasarkan jarak kamera, ukuran layar dan gerakan. |
| E26 | Penyaringan menurut sudut pandang | `SurfaceFilter.kt` `OrbitRaster.kt` | `Earth43Test.texturesAreBoundedAndTheRegionalShaderUsesTheSameCentres` | Gunakan penyaringan menurut sudut bila didukung. Jika tidak tersedia, gunakan penyaringan bilinear. |
| E27 | Peralihan citra lintas skala | `OrbitRaster.kt` | `EarthAssetTest.movingAtlasKeepsTheTourAlignedAtEveryInteractiveResolution` | Campur citra global, wilayah dan area gunung di batas skala. Pertahankan posisi geografisnya. |
| E28 | Resolusi sesuai luas di layar | `OrbitRaster.kt` `OrbitView.kt` | `OrbitTest.memoryBudgetLimitsPixelsInPortraitLandscapeAndSmallPreviews` | Sesuaikan jumlah piksel tampilan dengan luas globe, memori dan waktu gambar terakhir. |
| E29 | Pencahayaan bumi menurut waktu | `OrbitLight.kt` `OrbitView.kt` `SurfaceFilter.kt` | `Orbit43Test.lightRotatesWithGeographyAndLocalTime` | Hitung cahaya matahari berdasarkan menit dan orientasi kamera saat opsi waktu diaktifkan. |
| E30 | Atmosfer menurut jarak | `OrbitView.kt` | `TrailScreenTest.earthGlobeSelectsMountainSwitchesToPhotoAndKeepsSettings` | Redupkan lingkar atmosfer ketika mendekati permukaan agar jalur terbaca. |
| E31 | Relief lokal di wilayah gunung | `OrbitRelief.kt` `EarthFavorites.kt` `OrbitView.kt` | `Earth43Test.tiltDoesNotShiftSourcePixelAndReliefStaysOptional` | Tambahkan bayangan dari elevasi setempat di atas foto sesuai pilihan. Area tanpa foto rinci tetap menggunakan data yang tersedia. |
| E32 | Peralihan globe ke Medan 3D | `SceneCarry.kt` `EarthScreen.kt` `TerrainView.kt` `MainActivity.kt` | `TrailScreenTest.earthGlobeSelectsMountainSwitchesToPhotoAndKeepsSettings` | Bawa titik pusat, skala, putaran dan kemiringan yang sesuai. Jika memori cukup, pertahankan gambar terakhir sampai permukaan baru tampil. |
| E33 | Penerbangan kamera sesuai jarak | `OrbitCamera.kt` `OrbitLight.kt` `OrbitView.kt` | `Orbit43Test.closeFlightsDoNotTakeAsLongAsCrossCountry` | Atur durasi terbang menurut jarak, skala, putaran dan kemiringan. Perjalanan jauh memperlihatkan area lebih luas. |
| E34 | Orbit dengan ketinggian dan kemiringan | `OrbitCamera.kt` `EarthFavorites.kt` `OrbitView.kt` | `Orbit43Test.tiltedPinchKeepsAnchorAndRoundTrips` | Atur ketinggian virtual dan kemiringan hingga 56°. Jaga titik sentuh saat memperbesar atau memutar. |
| E35 | Tur beberapa gunung | `EarthFavorites.kt` `OrbitView.kt` | `TrailScreenTest.globe43TwoMountainTourCanStopAndReturnToTheGlobe` | Rangkai dua sampai delapan gunung atau jalankan tur tiga lokasi terdekat. Gerakan jari mengambil alih kamera. |
| E36 | Label puncak mempertimbangkan keterhalangan | `OrbitLight.kt` `OrbitView.kt` | `Orbit43Test.occludedNeedsTwoRealRidgeSamples` | Sembunyikan label puncak di balik relief saat ada bukti dari sampel elevasi. Penanda pribadi tetap tersedia. |
| E37 | Simpan sudut pandang favorit | `EarthFavorites.kt` `EarthScreen.kt` | `TrailScreenTest.globe43SavePoseOrbitAndSelectRegionalDetail` | Simpan hingga 40 sudut pandang beserta nama di perangkat. Pengguna dapat membuka atau menghapusnya. |

## Tur GPX · 15

| Kode | Fitur | Implementasi | Uji PC terkait | Perilaku dan batas |
|---|---|---|---|---|
| T21 | Interpolasi posisi seiring bingkai layar | `TourGuide.kt` `RoutePlayer.kt` `PlaybackClock.kt` | `Tour43Test.absoluteFrameDeadlinesSurvive60to144Hz` | Hitung posisi pecahan menurut waktu bingkai. Jadwal absolut menjaga laju pada simulasi layar 60, 90, 120 dan 144 Hz. |
| T22 | Percepatan kamera natural | `MapEngine.kt` `RoutePlayer.kt` `Skyline.kt` | `TrailScreenTest.playbackFollowsUntilPanAndRejoinsWithoutPausingInFullscreen` | Masuk kembali ke posisi indikator secara bertahap. Hindari melintasi putusnya jalur dengan gerak kamera buatan. |
| T23 | Jarak pandang menurut zoom dan laju | `TourGuide.kt` `RoutePlayer.kt` | `Tour43Test.adaptiveModeLooksAheadAndBrakesForBendsPostsAndJunctions` | Saat tur adaptif aktif, sesuaikan jarak pandang dengan lebar peta dalam meter dan laju pemutaran. |
| T24 | Antisipasi kelengkungan | `TourGuide.kt` `RouteIndex.kt` | `Tour43Test.adaptiveModeLooksAheadAndBrakesForBendsPostsAndJunctions` | Ukur perubahan arah di depan dalam satu segmen, termasuk saat rute diputar terbalik. |
| T25 | Batasi percepatan rotasi | `TourGuide.kt` `Skyline.kt` | `Tour43Test.cameraLimitsAngularAccelerationAcrossNorth` | Batasi kecepatan dan percepatan sudut dengan lintasan pendek melewati utara. |
| T26 | Perlambat di tikungan | `TourGuide.kt` `RoutePlayer.kt` | `Tour43Test.adaptiveModeLooksAheadAndBrakesForBendsPostsAndJunctions` | Tur adaptif mengurangi laju menjelang belokan dan mempercepat kembali secara bertahap. Mode Asli mempertahankan waktu GPX. |
| T27 | Perlambat di pos dan persimpangan | `TourGuide.kt` `RoutePlayer.kt` `FootNetwork.kt` | `Tour43Test.adaptiveModeLooksAheadAndBrakesForBendsPostsAndJunctions` | Gunakan jarak ke pos dan simpang yang dikenali di data lokal. Pilihan jeda otomatis tetap tersedia terpisah. |
| T28 | Zoom sesuai kerumitan | `MapEngine.kt` `OrbitView.kt` `TerrainView.kt` `RoutePlayer.kt` | `Tour43Test.adaptiveModeLooksAheadAndBrakesForBendsPostsAndJunctions` | Ubah pembesaran secara halus di lokasi rumit ketika mengikuti indikator. Lepaskan kendali saat pengguna menjelajah sendiri. |
| T29 | Mundur 10 atau 30 detik | `TourTools.kt` `RoutePlayer.kt` `TourGuide.kt` | `Tour43Test.rewindUsesActualPlaybackTimeAndNeverInterpolatesAcrossGaps` | Mundur berdasarkan riwayat waktu yang benar-benar diputar selama sesi, termasuk setelah ganti laju. |
| T30 | Ulang antara dua titik | `TourTools.kt` `RoutePlayer.kt` `TourGuide.kt` | `TrailScreenTest.tour43CanBookmarkAndLoopFromTransportWithoutEditingTheGpx` | Tandai A dan B minimal satu meter terpisah dalam satu segmen. Ulangi hanya bagian tersebut di arah yang dipilih. |
| T31 | Penanda bagian favorit | `TourTools.kt` `RoutePlayer.kt` | `TrailScreenTest.tour43CanBookmarkAndLoopFromTransportWithoutEditingTheGpx` | Simpan titik favorit sebagai indeks pecahan terkait rute. Titik berimpit di perjalanan pulang tetap dapat dibedakan. |
| T32 | Peralihan kamera tanpa menghentikan tur | `RoutePlayer.kt` `MainActivity.kt` `EarthScreen.kt` `TerrainView.kt` `TerrainFlight.kt` `GroundView.kt` | `TrailScreenTest.tour43PlaysAcrossMapTerrainAndGlobeUntilExplicitPause` | Pertahankan status putar atau jeda ketika berganti tampilan lewat kendali tur. Tersedia sepuluh sudut kamera medan termasuk Helikopter, Chase, Samping dan Puncak. |
| T33 | Statistik arah balik dan segmen | `TourGuide.kt` `RoutePanels.kt` `Journey.kt` `TerrainFlight.kt` | `Tour43Test.reverseStatisticsUseDownhillToSelectedStartAndRespectBothLegs` | Hitung sisa jarak, tanjakan dan kemiringan menurut arah serta batas pemutaran aktif. |
| T34 | Grafik mengikuti animasi | `RouteChart.kt` `RoutePanels.kt` `RoutePlayer.kt` | `TrailScreenTest.playbackFollowsUntilPanAndRejoinsWithoutPausingInFullscreen` | Gunakan kursor bingkai langsung untuk grafik. Perbarui angka ringkas lebih jarang agar tetap mudah dibaca. |
| T35 | Gestur layar penuh | `TourTools.kt` `RouteExplorer.kt` `RoutePlayer.kt` | `TrailScreenTest.tour43SwipeOnSpeedDoesNotStealFreePans` | Pada tombol laju, geser ke kiri untuk mundur dan ke kanan untuk putar atau jeda. Geser peta tetap melepas kamera tanpa menghentikan tur. |

## Medan 3D · 20

| Kode | Fitur | Implementasi | Uji PC terkait | Perilaku dan batas |
|---|---|---|---|---|
| D21 | Evaluasi GPU geometri OpenGL ES | `MeshTrial.kt` `TerrainView.kt` | `Mountain43Test.clinicalMeshNeverDrawsAMissingHeight` | Tersedia uji OpenGL ES terpisah di Medan 3D ketika tidak merekam. Geometri diuji di komputer. Waktu dan hasil gambar GPU fisik belum diukur. |
| D22 | Penggunaan ulang geometri | `TerrainScene.kt` | `EarthAssetTest.repeatedTerrainFramesUseRealElevationAndRecoverAfterInterruptedSunlight` | Gunakan ulang kisi elevasi, arah permukaan dan buffer kerja saat kamera berubah. |
| D23 | Detail menurut kesalahan layar | `TerrainScene.kt` `GroundView.kt` | `Mountain43Test.adaptiveAxesPreserveEverySharedBoundaryAlongTheCorridor` | Tentukan baris detail berdasarkan besarnya perubahan relief yang diproyeksikan ke layar. |
| D24 | Geometri dekat kamera | `TerrainScene.kt` `GroundView.kt` | `Mountain43Test.adaptiveAxesPreserveEverySharedBoundaryAlongTheCorridor` | Pertahankan sampel rapat di sekitar fokus dan gunakan seluruh kisi dalam mode Sudut mata. |
| D25 | Geometri koridor GPX | `TerrainScene.kt` `GroundView.kt` | `Mountain43Test.adaptiveAxesPreserveEverySharedBoundaryAlongTheCorridor` | Pertahankan garis kisi sekitar GPX selama bergerak. Berkas GPX dan elevasi asli tidak disederhanakan. |
| D26 | Perubahan detail bertahap | `TerrainScene.kt` `GroundView.kt` | `Mountain43Test.advancingZoomRevealsMoreRowsBeforeCrossingAnLodBoundary` | Perluas area rapat dari pusat menjelang perubahan tingkat zoom. Gambar penuh menyusul ketika kamera diam. |
| D27 | Sambungan batas medan | `TerrainScene.kt` `GroundView.kt` | `Mountain43Test.adaptiveAxesPreserveEverySharedBoundaryAlongTheCorridor` | Segitiga tetangga memakai indeks batas yang sama termasuk saat menggunakan selang sampel berbeda. |
| D28 | Tepian berdasarkan kedalaman | `TerrainScene.kt` `GroundView.kt` | `Mountain43Test.depthEdgeLeavesOcclusionDataAndSkyIntact` | Pertegas batas kedalaman pada medan tanpa mengubah data kedalaman atau menimpa langit. |
| D29 | Arah permukaan stabil | `TerrainScene.kt` | `MapDetailsTest.realLandscapesRemainDistinctAndReachHighResolutionInFiveRegions` | Gunakan turunan elevasi yang dihitung pada kisi asli agar arah permukaan stabil ketika berpindah tingkat detail. |
| D30 | Bayangan mengikuti matahari | `TerrainScene.kt` `TerrainView.kt` `MountainLight.kt` | `EarthAssetTest.photographyRespectsSlopeMaskDrapeAndRecordedGeometry` | Gunakan posisi matahari dari lokasi, tanggal dan jam, serta hitung ulang bayangan saat arah cahaya berubah. |
| D31 | Cahaya lingkungan | `TerrainScene.kt` | `MapDetailsTest.realLandscapesRemainDistinctAndReachHighResolutionInFiveRegions` | Pertahankan cahaya baur berdasarkan relief untuk membantu membaca lereng teduh. |
| D32 | Warna berdasarkan arah dan kemiringan lereng | `GroundView.kt` `TerrainScene.kt` `TerrainView.kt` | `TrailScreenTest.terrain43InspectARealSurfaceAndTryFourMoreCameras` | Gunakan pilihan Arah untuk membedakan arah turun lereng dan intensitas kemiringan. Tersedia juga mode Ketinggian dan Kemiringan. |
| D33 | Tekstur sudut rendah | `TerrainScene.kt` | `EarthAssetTest.photographyRespectsSlopeMaskDrapeAndRecordedGeometry` | Gabungkan sampel foto saat memandang lereng dari sudut rendah. Citra tetap dibatasi resolusi sumber. |
| D34 | Presisi proyeksi GPX | `TerrainScene.kt` `TerrainFlight.kt` | `MapDetailsTest.flightMarkerStaysCentredAcrossYawTiltAndZoomWithoutJoiningSegments` | Proyeksikan jalur relatif terhadap titik pusat lokal dan gunakan kedalaman permukaan saat menggambar penanda. |
| D35 | Lebar garis kontur di layar | `TerrainScene.kt` | `MapDetailsTest.hdUsesTheNativeTerrainAndContoursPreserveTheTrackAndGpxBreak` | Sesuaikan tebal dan interval kontur dengan skala tampilan serta perspektif. |
| D36 | Kamera pejalan mempertimbangkan lereng depan | `TerrainScene.kt` `TerrainFlight.kt` | `MountainLensTest.walkingRayCanMissSkyAndSeeGroundOnTheSameView` | Gunakan tiga sampel relief di depan untuk menyesuaikan kemiringan kamera pejalan. Pohon dan bangunan tidak dimodelkan. |
| D37 | Kamera bebas 3D | `GroundInspector.kt` `TerrainView.kt` | `TrailScreenTest.terrain43InspectARealSurfaceAndTryFourMoreCameras` | Atur arah, sudut, pembesaran dan pusat secara bebas, lalu kembalikan orientasi ke utara. |
| D38 | Penampang interaktif | `MountainLight.kt` `TerrainView.kt` | `TrailScreenTest.terrain43CrossSectionAndSurfaceComparisonStayOnTheSameRoute` | Ketuk atau geser profil penampang untuk membaca ketinggian dan jarak. Arah pembacaan dapat dibalik. |
| D39 | Periksa tinggi, kemiringan dan arah | `GroundView.kt` `GroundInspector.kt` `TerrainView.kt` | `TrailScreenTest.terrain43InspectARealSurfaceAndTryFourMoreCameras` | Tekan lama untuk melihat titik potong dengan medan, perkiraan tinggi dan arah turun. Langit tidak menghasilkan titik. |
| D40 | Bandingkan citra, kontur dan relief | `TerrainScene.kt` `TerrainView.kt` | `TrailScreenTest.terrain43CrossSectionAndSurfaceComparisonStayOnTheSameRoute` | Bandingkan foto, kontur dan relief pada kamera yang sama dengan pembagi yang bisa digeser di area bercitra. |

## Kinerja dan ukuran · 15

| Kode | Fitur | Implementasi | Uji PC terkait | Perilaku dan batas |
|---|---|---|---|---|
| P13 | Penjadwalan sesuai refresh rate | `TourGuide.kt` `OrbitView.kt` `TerrainView.kt` | `Tour43Test.absoluteFrameDeadlinesSurvive60to144Hz` | Pilih bingkai berdasarkan waktu layar dan sasaran animasi. Frekuensi aktual masih bergantung perangkat. |
| P14 | Anggaran waktu sesuai target FPS | `TerrainCamera.kt` `TerrainView.kt` `OrbitView.kt` | `Performance43Test.budgetsRespectFrameTargetAndCanScaleUpOnlyAfterSustainedHeadroom` | Sesuaikan anggaran dengan sasaran 30 atau 60 FPS dan hasil beberapa bingkai. Naikkan kualitas hanya jika ruang memori memadai. |
| P15 | Penggunaan ulang bitmap yang aman | `FramePolicy.kt` `OrbitView.kt` `TerrainView.kt` | `Earth43Test.scratchNeverReusesPublishedImage` | Batasi pemakaian ulang bitmap ke gambar kerja yang belum ditampilkan. Gambar yang sudah diserahkan ke layar tetap utuh. |
| P16 | Buffer geometri dan tekstur | `TerrainScene.kt` `OrbitLight.kt` | `Earth43Test.texturesAreBoundedAndTheRegionalShaderUsesTheSameCentres` | Pertahankan buffer permukaan dan tekstur yang masih sesuai untuk mengurangi alokasi ketika kamera bergerak. |
| P17 | Pisahkan kamera dan penggambaran permukaan | `OrbitView.kt` `TerrainView.kt` `RoutePlayer.kt` | `TrailScreenTest.playInTerrainKeepsMovingDuringPanAndRefocusesInFullscreen` | Pisahkan waktu indikator dan pose kamera dari penyelesaian raster. Utamakan pose terbaru dan pertahankan tampilan sebelumnya. |
| P18 | Durasi GPU bila tersedia | `RenderMonitor.kt` `FramePolicy.kt` | `Performance43Test.lateTimeGpuAndCollectorNumbersAreOptionalAndIndependent` | Laporkan waktu GPU persentil ke-95 bila sistem menyediakannya. Tidak ada estimasi palsu ketika metrik kosong. |
| P19 | Batas pekerjaan latar | `FramePolicy.kt` `OrbitView.kt` `TerrainView.kt` `TerrainScene.kt` `GroundView.kt` | `Performance43Test.budgetsRespectFrameTargetAndCanScaleUpOnlyAfterSustainedHeadroom` | Batasi antrean dan persiapan saat daya terbatas. Medan membagi bidang gambar menjadi maksimal tiga bagian pada perangkat dengan sedikitnya enam inti dan sumber daya yang memadai. |
| P20 | Prioritas GPS dan penyimpanan | `FramePolicy.kt` `MapUI.kt` `TerrainView.kt` | `TrailScreenTest.gpsStaleFixNeverMovesCameraAndPanKeepsRecordingIndependent` | Saat merekam, gunakan satu pekerja gambar dan matikan persiapan ubin spekulatif. Antrean rekaman dan penyimpanan tetap terpisah. |
| P21 | Penyesuaian bertahap terhadap suhu | `FramePolicy.kt` `Graphics.kt` `TerrainCamera.kt` | `Performance43Test.thermalRecoveryIsSlowerThanProtection` | Kurangi pekerjaan bertahap saat suhu meningkat. Tunggu beberapa pembacaan sebelum memulihkan kualitas. |
| P22 | Alokasi dan jeda pengumpulan sampah | `FramePolicy.kt` `RenderMonitor.kt` | `Performance43Test.lateTimeGpuAndCollectorNumbersAreOptionalAndIndependent` | Laporkan perubahan alokasi, jumlah pengumpulan sampah dan waktu pemblokiran bila tersedia, selama pengukuran lokal. |
| P23 | Pembatalan pekerjaan grafis | `TerrainView.kt` `OrbitView.kt` | `TrailScreenTest.playInTerrainKeepsMovingDuringPanAndRefocusesInFullscreen` | Batalkan perincian yang sudah usang dan gabungkan gerakan masuk sehingga hasil lama tidak menimpa tampilan terkini. |
| P24 | Pemuatan awal saat senggang | `OrbitLight.kt` `OrbitView.kt` `MapEngine.kt` | `Earth43Test.warmupIsLimitedToOneNearbySheetWithRoomForTheNextFrame` | Siapkan satu lembar lokal terdekat saat senggang dengan cukup memori. Prioritaskan ubin terlihat di peta. |
| P25 | Durasi bingkai yang terlambat | `RenderMonitor.kt` | `Performance43Test.lateTimeGpuAndCollectorNumbersAreOptionalAndIndependent` | Ukur seberapa lama bingkai melampaui tenggat, terpisah dari hitungan laporan sistem yang terlewat. |
| P26 | Profil performa perangkat lokal | `FramePolicy.kt` `Graphics.kt` | `Performance43Test.lateTimeGpuAndCollectorNumbersAreOptionalAndIndependent` | Setelah 120 sampel yang memadai, pengguna dapat menerapkan atau menghapus profil per tampilan. Tidak menyimpan posisi. |
| P27 | Kompresi ikhtisar peta | `OverviewStream.kt` `Overview.kt` | `Overview43Test.everyOverviewBitSurvivesPacking` | Kemas ulang bentuk ikhtisar nasional dengan selisih bit koordinat. Periksa setiap koordinat hasil pemulihan terhadap data acuan. |

## Kontrol dan aksesibilitas · 10

| Kode | Fitur | Implementasi | Uji PC terkait | Perilaku dan batas |
|---|---|---|---|---|
| U01 | Sembunyikan kontrol otomatis | `FieldPanel.kt` `MapUI.kt` | `Control43Test.expirationNeverHidesButtonsWhilePressedOrAfterANewContact` | Atur kontrol tetap terlihat atau menghilang setelah 5, 10 atau 20 detik. Sentuh untuk memunculkan kembali. Tahan jari menunda penghitung. |
| U02 | Posisi tombol | `FieldPanel.kt` `MapUI.kt` | `TrailScreenTest.field43ControlsKeepLocationReachableAndRestoreWithOneTouch` | Pilih sisi dan ketinggian tombol posisi. Layar pendek memakai susunan ringkas. |
| U03 | Pintasan yang dapat diatur | `FieldPanel.kt` `FieldControls.kt` `MapUI.kt` | `TrailScreenTest.field43ControlsKeepLocationReachableAndRestoreWithOneTouch` | Pilih pintasan peta di atas penanda. Medan 3D tetap dapat dibuka dari alat cepat. |
| U04 | Kontras luar ruang | `FieldPanel.kt` `MainActivity.kt` | `TrailScreenTest.field43ControlsKeepLocationReachableAndRestoreWithOneTouch` | Aktifkan kontras luar ruang dengan teks lebih tegas dan latar pekat tanpa mengganti kecerahan sistem. |
| U05 | Transparansi panel | `FieldPanel.kt` `Design.kt` | `Control43Test.oldGraphicsKeepUserSelectionsAndAccessibleDefaults` | Pilih latar pekat atau dua tingkat tembus pada tombol dan status yang mendukung. Kontras luar ruang mengutamakan keterbacaan. |
| U06 | Umpan balik getar | `FieldPanel.kt` `Design.kt` | `TrailScreenTest.field43ControlsKeepLocationReachableAndRestoreWithOneTouch` | Umpan balik sentuhan bersifat opsional dan mengikuti pengaturan HP. Getar fisik belum diuji. |
| U07 | Pratinjau pengaturan | `FieldPanel.kt` `Graphics.kt` | `TrailScreenTest.field43ControlsKeepLocationReachableAndRestoreWithOneTouch` | Lihat contoh jalur dan susunan tombol di pengaturan. Indikator di panel contoh memakai data simulasi. |
| U08 | Navigasi minimalis | `FieldPanel.kt` `Tracking.kt` `MapUI.kt` | `TrailScreenTest.field43ControlsKeepLocationReachableAndRestoreWithOneTouch` | Mulai dengan alat ringkas sambil mempertahankan akses lokasi dan kontrol rekaman. |
| U09 | Susun statistik dengan geser | `MetricOrder.kt` `DashboardTools.kt` | `TrailScreenTest.dashboard43DragReordersValuesForJustTheSelectedMode` | Geser metrik untuk menyusun ulang dasbor per mode. Pilihan manual dan aksi aksesibilitas tersedia. |
| U10 | Orientasi saat berpindah tampilan | `MainActivity.kt` `MapUI.kt` `EarthScreen.kt` `TerrainView.kt` | `TrailScreenTest.sameCursorSurvivesReturningFromGlobeAndSwitchingToTerrain` | Pertahankan putaran, skala dan pusat yang sesuai ketika berpindah tampilan atau pilih utara di atas. |

## Pemeriksaan tambahan atas rekaman

Bagian ini melengkapi 105 butir di atas. Uji menggunakan lintasan buatan dan data peta bawaan.

- `RecordingTest.precise43KeepsColdAndSmallSamplesAndSplitsARealReceiverGap` memeriksa stabilisasi awal, langkah kecil dan pemisahan segmen tanpa menarik garis panjang melewati jeda sinyal.
- `Precision43Test.repeatedPositionDuringStepsStopsGuidanceUntilAPositionChanges` dan `Precision43Test.delayedFixCannotConsumeFutureStepsOrReviveOldOnes` memeriksa koordinat tertahan selama ada bukti gerak serta perbedaan waktu antara sensor langkah dan GPS.
- `Precision43Test.heightRejectsAnIsolatedSpikeAndDoesNotJoinSegments` memeriksa lonjakan ketinggian, pergantian sumber dan pemisahan segmen. `Precision43Test.gapsBetweenActualReadingsAndSavedPointsAreDifferent` memeriksa grafik laju dan sela waktu.
- `AndongProfileTest.examineTheLocalSummitAndAccessPaths` membaca model ketinggian dan setapak di arsip Indonesia. `TrailScreenTest.andong43ShowsTheReferenceSeparateFromTheMeasuredProfile` menguji pencarian berdasarkan nama dan wilayah.
- `TrailScreenTest.andong43ReportExplainsGapsAndComparesTheMapWithoutSavingOverHistory` memeriksa dua grafik laju, hasil perbandingan dengan setapak serta titik yang dibuka di peta. Jejak dan isi riwayat sesudahnya diperiksa kembali.
- `Map43DrawingTest.replayKeepsARealGapAtABlockBoundaryThroughReverseRotationAndZoom` memeriksa celah pada garis rekaman saat putar balik. `Mountain43Test.extraCamerasKeepTheSamePlayheadAndHaveIndependentSightLines` memeriksa perbedaan sudut kamera di sepanjang satu tur.
- `SurveyTest.trace43MeasuresPerpendicularGapsAndSeparatesUnknownCoverage` dan `SurveyTest.trace43SamplesBothEndsAndCancelsBeforeOpeningAnotherTile` memeriksa jarak mendatar ke setapak, data yang tidak tersedia, kedua ujung jejak dan pembatalan.
- `Map43DrawingTest.exposedPatchUsesOnlyCachedGeographicReliefAndNeverCoversNativeTiles` memeriksa cakupan sementara pada tepi layar. `Map43DrawingTest.aPartialWideLevelSurvivesRapidZoomEvenAfterTrimmingTheCache` memeriksa retensi saat memori terbatas.
- `Gps43Test.movementOutlierOnlyAffectsDisplayUntilCorroborated` menguji perbedaan penanda hasil penyaringan dan titik rekaman. `TrailScreenTest.gps43PanDoesNotHideTheWarningOrCoverTheElevationChip` juga mengukur batas kedua label di layar.
- `Performance43Test.terrainDoesNotAddWorkersDuringRecordingOrOnSmallDevices` memeriksa batas pemrosesan permukaan. `EarthAssetTest.movingAtlasKeepsTheTourAlignedAtEveryInteractiveResolution` membandingkan hasil per piksel dan posisi penanda antara penggambaran tunggal dan paralel.
- `Precision43Test.coldFixWithNoVelocityGetsOneConfirmationAndPreservesMeasuredMovement` menguji bacaan awal saat HP tidak memberi kecepatan. `Precision43Test.rawCsvKeepsNegativeNumbersAndGuardsTextWithoutChangingTheColumns` dan `TrailScreenTest.gps43ReportAllowsRawExportWhenNoPointWasAccepted` menguji tanda minus, perlindungan kolom teks dan laporan yang seluruh bacaannya disaring.
