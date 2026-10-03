package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.VoiceProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface VoiceProfileDao {
    @Query("SELECT * FROM voice_profiles ORDER BY isSystemPreset DESC, createdAt DESC")
    fun getAllProfiles(): Flow<List<VoiceProfile>>

    @Query("SELECT * FROM voice_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileById(id: String): VoiceProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: VoiceProfile)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfiles(profiles: List<VoiceProfile>)

    @Update
    suspend fun updateProfile(profile: VoiceProfile)

    @Delete
    suspend fun deleteProfile(profile: VoiceProfile)

    @Query("DELETE FROM voice_profiles WHERE id = :id AND isSystemPreset = 0")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM voice_profiles")
    suspend fun getCount(): Int
}
