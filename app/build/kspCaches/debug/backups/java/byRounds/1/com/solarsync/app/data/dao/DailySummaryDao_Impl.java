package com.solarsync.app.data.dao;

import android.database.Cursor;
import android.os.CancellationSignal;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.CoroutinesRoom;
import androidx.room.EntityInsertionAdapter;
import androidx.room.RoomDatabase;
import androidx.room.RoomSQLiteQuery;
import androidx.room.util.CursorUtil;
import androidx.room.util.DBUtil;
import androidx.sqlite.db.SupportSQLiteStatement;
import com.solarsync.app.data.entity.DailySummaryEntity;
import java.lang.Class;
import java.lang.Exception;
import java.lang.Integer;
import java.lang.Object;
import java.lang.Override;
import java.lang.String;
import java.lang.SuppressWarnings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import javax.annotation.processing.Generated;
import kotlin.Unit;
import kotlin.coroutines.Continuation;
import kotlinx.coroutines.flow.Flow;

@Generated("androidx.room.RoomProcessor")
@SuppressWarnings({"unchecked", "deprecation"})
public final class DailySummaryDao_Impl implements DailySummaryDao {
  private final RoomDatabase __db;

  private final EntityInsertionAdapter<DailySummaryEntity> __insertionAdapterOfDailySummaryEntity;

  public DailySummaryDao_Impl(@NonNull final RoomDatabase __db) {
    this.__db = __db;
    this.__insertionAdapterOfDailySummaryEntity = new EntityInsertionAdapter<DailySummaryEntity>(__db) {
      @Override
      @NonNull
      protected String createQuery() {
        return "INSERT OR REPLACE INTO `daily_summary` (`date`,`totalSteps`,`avgHeartRate`,`maxHeartRate`,`minHeartRate`,`activeMinutes`,`lastUpdated`) VALUES (?,?,?,?,?,?,?)";
      }

      @Override
      protected void bind(@NonNull final SupportSQLiteStatement statement,
          @NonNull final DailySummaryEntity entity) {
        statement.bindString(1, entity.getDate());
        statement.bindLong(2, entity.getTotalSteps());
        statement.bindDouble(3, entity.getAvgHeartRate());
        statement.bindLong(4, entity.getMaxHeartRate());
        statement.bindLong(5, entity.getMinHeartRate());
        statement.bindLong(6, entity.getActiveMinutes());
        statement.bindLong(7, entity.getLastUpdated());
      }
    };
  }

  @Override
  public Object upsert(final DailySummaryEntity summary,
      final Continuation<? super Unit> $completion) {
    return CoroutinesRoom.execute(__db, true, new Callable<Unit>() {
      @Override
      @NonNull
      public Unit call() throws Exception {
        __db.beginTransaction();
        try {
          __insertionAdapterOfDailySummaryEntity.insert(summary);
          __db.setTransactionSuccessful();
          return Unit.INSTANCE;
        } finally {
          __db.endTransaction();
        }
      }
    }, $completion);
  }

  @Override
  public Flow<List<DailySummaryEntity>> getRecent(final int limit) {
    final String _sql = "SELECT * FROM daily_summary ORDER BY date DESC LIMIT ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindLong(_argIndex, limit);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"daily_summary"}, new Callable<List<DailySummaryEntity>>() {
      @Override
      @NonNull
      public List<DailySummaryEntity> call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfDate = CursorUtil.getColumnIndexOrThrow(_cursor, "date");
          final int _cursorIndexOfTotalSteps = CursorUtil.getColumnIndexOrThrow(_cursor, "totalSteps");
          final int _cursorIndexOfAvgHeartRate = CursorUtil.getColumnIndexOrThrow(_cursor, "avgHeartRate");
          final int _cursorIndexOfMaxHeartRate = CursorUtil.getColumnIndexOrThrow(_cursor, "maxHeartRate");
          final int _cursorIndexOfMinHeartRate = CursorUtil.getColumnIndexOrThrow(_cursor, "minHeartRate");
          final int _cursorIndexOfActiveMinutes = CursorUtil.getColumnIndexOrThrow(_cursor, "activeMinutes");
          final int _cursorIndexOfLastUpdated = CursorUtil.getColumnIndexOrThrow(_cursor, "lastUpdated");
          final List<DailySummaryEntity> _result = new ArrayList<DailySummaryEntity>(_cursor.getCount());
          while (_cursor.moveToNext()) {
            final DailySummaryEntity _item;
            final String _tmpDate;
            _tmpDate = _cursor.getString(_cursorIndexOfDate);
            final int _tmpTotalSteps;
            _tmpTotalSteps = _cursor.getInt(_cursorIndexOfTotalSteps);
            final float _tmpAvgHeartRate;
            _tmpAvgHeartRate = _cursor.getFloat(_cursorIndexOfAvgHeartRate);
            final int _tmpMaxHeartRate;
            _tmpMaxHeartRate = _cursor.getInt(_cursorIndexOfMaxHeartRate);
            final int _tmpMinHeartRate;
            _tmpMinHeartRate = _cursor.getInt(_cursorIndexOfMinHeartRate);
            final int _tmpActiveMinutes;
            _tmpActiveMinutes = _cursor.getInt(_cursorIndexOfActiveMinutes);
            final long _tmpLastUpdated;
            _tmpLastUpdated = _cursor.getLong(_cursorIndexOfLastUpdated);
            _item = new DailySummaryEntity(_tmpDate,_tmpTotalSteps,_tmpAvgHeartRate,_tmpMaxHeartRate,_tmpMinHeartRate,_tmpActiveMinutes,_tmpLastUpdated);
            _result.add(_item);
          }
          return _result;
        } finally {
          _cursor.close();
        }
      }

      @Override
      protected void finalize() {
        _statement.release();
      }
    });
  }

  @Override
  public Object getByDate(final String date,
      final Continuation<? super DailySummaryEntity> $completion) {
    final String _sql = "SELECT * FROM daily_summary WHERE date = ?";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 1);
    int _argIndex = 1;
    _statement.bindString(_argIndex, date);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<DailySummaryEntity>() {
      @Override
      @Nullable
      public DailySummaryEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfDate = CursorUtil.getColumnIndexOrThrow(_cursor, "date");
          final int _cursorIndexOfTotalSteps = CursorUtil.getColumnIndexOrThrow(_cursor, "totalSteps");
          final int _cursorIndexOfAvgHeartRate = CursorUtil.getColumnIndexOrThrow(_cursor, "avgHeartRate");
          final int _cursorIndexOfMaxHeartRate = CursorUtil.getColumnIndexOrThrow(_cursor, "maxHeartRate");
          final int _cursorIndexOfMinHeartRate = CursorUtil.getColumnIndexOrThrow(_cursor, "minHeartRate");
          final int _cursorIndexOfActiveMinutes = CursorUtil.getColumnIndexOrThrow(_cursor, "activeMinutes");
          final int _cursorIndexOfLastUpdated = CursorUtil.getColumnIndexOrThrow(_cursor, "lastUpdated");
          final DailySummaryEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpDate;
            _tmpDate = _cursor.getString(_cursorIndexOfDate);
            final int _tmpTotalSteps;
            _tmpTotalSteps = _cursor.getInt(_cursorIndexOfTotalSteps);
            final float _tmpAvgHeartRate;
            _tmpAvgHeartRate = _cursor.getFloat(_cursorIndexOfAvgHeartRate);
            final int _tmpMaxHeartRate;
            _tmpMaxHeartRate = _cursor.getInt(_cursorIndexOfMaxHeartRate);
            final int _tmpMinHeartRate;
            _tmpMinHeartRate = _cursor.getInt(_cursorIndexOfMinHeartRate);
            final int _tmpActiveMinutes;
            _tmpActiveMinutes = _cursor.getInt(_cursorIndexOfActiveMinutes);
            final long _tmpLastUpdated;
            _tmpLastUpdated = _cursor.getLong(_cursorIndexOfLastUpdated);
            _result = new DailySummaryEntity(_tmpDate,_tmpTotalSteps,_tmpAvgHeartRate,_tmpMaxHeartRate,_tmpMinHeartRate,_tmpActiveMinutes,_tmpLastUpdated);
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @Override
  public Flow<DailySummaryEntity> getLatest() {
    final String _sql = "SELECT * FROM daily_summary ORDER BY date DESC LIMIT 1";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    return CoroutinesRoom.createFlow(__db, false, new String[] {"daily_summary"}, new Callable<DailySummaryEntity>() {
      @Override
      @Nullable
      public DailySummaryEntity call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final int _cursorIndexOfDate = CursorUtil.getColumnIndexOrThrow(_cursor, "date");
          final int _cursorIndexOfTotalSteps = CursorUtil.getColumnIndexOrThrow(_cursor, "totalSteps");
          final int _cursorIndexOfAvgHeartRate = CursorUtil.getColumnIndexOrThrow(_cursor, "avgHeartRate");
          final int _cursorIndexOfMaxHeartRate = CursorUtil.getColumnIndexOrThrow(_cursor, "maxHeartRate");
          final int _cursorIndexOfMinHeartRate = CursorUtil.getColumnIndexOrThrow(_cursor, "minHeartRate");
          final int _cursorIndexOfActiveMinutes = CursorUtil.getColumnIndexOrThrow(_cursor, "activeMinutes");
          final int _cursorIndexOfLastUpdated = CursorUtil.getColumnIndexOrThrow(_cursor, "lastUpdated");
          final DailySummaryEntity _result;
          if (_cursor.moveToFirst()) {
            final String _tmpDate;
            _tmpDate = _cursor.getString(_cursorIndexOfDate);
            final int _tmpTotalSteps;
            _tmpTotalSteps = _cursor.getInt(_cursorIndexOfTotalSteps);
            final float _tmpAvgHeartRate;
            _tmpAvgHeartRate = _cursor.getFloat(_cursorIndexOfAvgHeartRate);
            final int _tmpMaxHeartRate;
            _tmpMaxHeartRate = _cursor.getInt(_cursorIndexOfMaxHeartRate);
            final int _tmpMinHeartRate;
            _tmpMinHeartRate = _cursor.getInt(_cursorIndexOfMinHeartRate);
            final int _tmpActiveMinutes;
            _tmpActiveMinutes = _cursor.getInt(_cursorIndexOfActiveMinutes);
            final long _tmpLastUpdated;
            _tmpLastUpdated = _cursor.getLong(_cursorIndexOfLastUpdated);
            _result = new DailySummaryEntity(_tmpDate,_tmpTotalSteps,_tmpAvgHeartRate,_tmpMaxHeartRate,_tmpMinHeartRate,_tmpActiveMinutes,_tmpLastUpdated);
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
        }
      }

      @Override
      protected void finalize() {
        _statement.release();
      }
    });
  }

  @Override
  public Object getAllTimeSteps(final Continuation<? super Integer> $completion) {
    final String _sql = "SELECT SUM(totalSteps) FROM daily_summary";
    final RoomSQLiteQuery _statement = RoomSQLiteQuery.acquire(_sql, 0);
    final CancellationSignal _cancellationSignal = DBUtil.createCancellationSignal();
    return CoroutinesRoom.execute(__db, false, _cancellationSignal, new Callable<Integer>() {
      @Override
      @Nullable
      public Integer call() throws Exception {
        final Cursor _cursor = DBUtil.query(__db, _statement, false, null);
        try {
          final Integer _result;
          if (_cursor.moveToFirst()) {
            final Integer _tmp;
            if (_cursor.isNull(0)) {
              _tmp = null;
            } else {
              _tmp = _cursor.getInt(0);
            }
            _result = _tmp;
          } else {
            _result = null;
          }
          return _result;
        } finally {
          _cursor.close();
          _statement.release();
        }
      }
    }, $completion);
  }

  @NonNull
  public static List<Class<?>> getRequiredConverters() {
    return Collections.emptyList();
  }
}
